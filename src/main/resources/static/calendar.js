"use strict";
(() => {
  const demoEventForm = eventForm;
  let notificationsNeedRender = false;
  let focus = today(),
    mode = "month",
    zone = "Asia/Seoul",
    cacheKey = "",
    pendingKey = "",
    failedKey = "",
    errorText = "",
    ticket = 0;
  let occurrences = [],
    deadlines = [],
    noteFilter = "all",
    noteKind = "all";
  const iso = (d) => d.toISOString().slice(0, 10);
  const date = (s) => new Date(s + "T00:00:00Z");
  const add = (s, n) => {
    const d = date(s);
    d.setUTCDate(d.getUTCDate() + n);
    return iso(d);
  };
  const dayInZone = (instant) =>
    new Intl.DateTimeFormat("sv-SE", {
      timeZone: zone,
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
    }).format(new Date(instant));
  const timeInZone = (instant) =>
    new Intl.DateTimeFormat("ko-KR", {
      timeZone: zone,
      hour: "2-digit",
      minute: "2-digit",
      hour12: false,
    }).format(new Date(instant));
  function range() {
    if (mode === "day") return { from: focus, to: add(focus, 1) };
    if (mode === "week") {
      const from = add(focus, -date(focus).getUTCDay());
      return { from, to: add(from, 7) };
    }
    const d = date(focus);
    d.setUTCDate(1);
    const from = add(iso(d), -d.getUTCDay());
    return { from, to: add(from, 42) };
  }
  function key() {
    const r = range();
    return [me?.id || "demo", mode, zone, r.from, r.to].join(":");
  }
  function timezoneOptions(selected) {
    const zones = [
      ...new Set([
        selected,
        "UTC",
        "Asia/Seoul",
        ...(Intl.supportedValuesOf?.("timeZone") || [
          "America/New_York",
          "Europe/London",
          "Asia/Tokyo",
        ]),
      ]),
    ];
    return zones
      .map(
        (z) =>
          `<option value="${escapeHtml(z)}" ${z === selected ? "selected" : ""}>${escapeHtml(z)}</option>`,
      )
      .join("");
  }
  const leads = (selected) =>
    [
      [-1, "알림 없음"],
      [0, "해당 시각"],
      [5, "5분 전"],
      [15, "15분 전"],
      [30, "30분 전"],
      [60, "1시간 전"],
      [1440, "하루 전"],
      [10080, "일주일 전"],
    ]
      .map(
        ([n, label]) =>
          `<option value="${n}" ${Number(selected) === n ? "selected" : ""}>${label}</option>`,
      )
      .join("");
  function eventDates(e) {
    if (e.allDay) return { from: e.startDate, to: e.endDate };
    return {
      from: dayInZone(e.start),
      to: add(dayInZone(new Date(new Date(e.end).getTime() - 1)), 1),
    };
  }
  calendarView = () => {
    const r = range(),
      ready = !me || cacheKey === key(),
      currentMonth = focus.slice(0, 7);
    const dataEvents = me
      ? occurrences
      : data.events.map((e) => ({
          ...e,
          occurrence: e.date,
          allDay: false,
          start: e.date + "T" + (e.time || "09:00") + ":00+09:00",
          end: new Date(
            new Date(
              e.date + "T" + (e.time || "09:00") + ":00+09:00",
            ).getTime() + 3600000,
          ).toISOString(),
        }));
    const tasks = me ? deadlines : data.tasks;
    const controls = `<div class="calendar-controls"><div>${["month", "week", "day"].map((v, i) => `<button data-cal-mode="${v}" class="${mode === v ? "primary" : "subtle"}" aria-pressed="${mode === v}">${["월", "주", "일"][i]}</button>`).join("")}</div><label>표시 시간대<select id="calendar-zone" aria-label="표시 시간대">${timezoneOptions(zone)}</select></label></div>`;
    const grid = Array.from(
      { length: Math.round((date(r.to) - date(r.from)) / 86400000) },
      (_, i) => {
        const day = add(r.from, i),
          weekday = date(day).getUTCDay();
        return `<div class="calendar-cell ${mode === "month" && day.slice(0, 7) !== currentMonth ? "outside" : ""}"><button class="day-number ${day === dayInZone(new Date()) ? "today" : ""}" data-date="${day}">${mode === "month" ? Number(day.slice(-2)) : day + " " + ["일", "월", "화", "수", "목", "금", "토"][weekday]}</button>${
          ready
            ? dataEvents
                .filter((e) => {
                  const dates = eventDates(e);
                  return dates.from <= day && dates.to > day;
                })
                .map(
                  (e) =>
                    `<button class="calendar-event" data-event="${e.id}" data-occurrence="${e.occurrence}">${e.allDay ? "종일" : timeInZone(e.start)} ${escapeHtml(e.title)}${e.frequency && e.frequency !== "NONE" ? " ↻" : ""}</button>`,
                )
                .join("") +
              tasks
                .filter((t) => t.due === day)
                .map(
                  (t) =>
                    `<button class="calendar-task" data-edit-task="${t.id}">${t.status === "완료" ? "✓" : "○"} ${escapeHtml(t.title)}</button>`,
                )
                .join("")
            : ""
        }</div>`;
      },
    ).join("");
    return (
      heading(
        "CALENDAR",
        "나의 일정",
        "일정·반복과 업무 마감을 함께 확인하세요.",
        button("새 일정", "new-event", "primary", "plus"),
      ) +
      `<section class="card calendar-card">${controls}<div class="calendar-toolbar"><h2>${mode === "month" ? focus.slice(0, 7) : r.from + " ~ " + add(r.to, -1)}</h2><div>${button("‹", "prev-month", "subtle")}${button("오늘", "today-month", "subtle")}${button("›", "next-month", "subtle")}</div></div>${!ready ? `<p role="status" class="calendar-load">${failedKey === key() ? escapeHtml(errorText) + button("다시 시도", "calendar-retry", "subtle") : "일정을 불러오는 중…"}</p>` : ""}<div class="calendar-grid ${mode === "day" ? "calendar-day" : mode === "week" ? "calendar-week" : ""}">${mode === "month" ? ["일", "월", "화", "수", "목", "금", "토"].map((d) => `<div class="weekday">${d}</div>`).join("") : ""}${grid}</div><div class="calendar-key"><i class="purple"></i> 일정 <i class="blue"></i> 업무 마감 <span>${escapeHtml(zone)}</span></div></section>`
    );
  };
  window.DIMCalendarReset = () => {
    notificationsNeedRender = false;
    ticket++;
    cacheKey = pendingKey = failedKey = "";
    occurrences = [];
    deadlines = [];
  };
  window.DIMCalendarOnRender = () => {
    if (
      view !== "calendar" ||
      !me ||
      cacheKey === key() ||
      pendingKey === key() ||
      failedKey === key()
    )
      return;
    const expected = key(),
      sequence = ++ticket,
      owner = me.id,
      r = range();
    pendingKey = expected;
    request("/api/calendar?" + new URLSearchParams({ ...r, timezone: zone }))
      .then((result) => {
        if (sequence !== ticket || owner !== me?.id || expected !== key())
          return;
        data.events = result.events;
        occurrences = result.occurrences;
        deadlines = result.deadlines;
        cacheKey = expected;
        pendingKey = "";
        if (view === "calendar") renderContent();
      })
      .catch((error) => {
        if (sequence !== ticket || owner !== me?.id) return;
        pendingKey = "";
        failedKey = expected;
        errorText = error.message;
        if (view === "calendar") renderContent();
      });
  };
  async function change(path, method, body) {
    const result = await taskOperation(path, method, body);
    window.DIMCalendarReset();
    return result;
  }
  function localValue(instant, timezone) {
    const d = new Date(instant);
    const parts = new Intl.DateTimeFormat("sv-SE", {
      timeZone: timezone,
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
      hourCycle: "h23",
    }).format(d);
    return parts.replace(" ", "T");
  }
  eventForm = (day = focus, id = null, occurrence = null) => {
    if (!me) return demoEventForm(day, id);
    if (!data.pages.length) return toast("먼저 페이지를 만들어 주세요.");
    const event = data.events.find((e) => e.id === id),
      original =
        event && occurrence
          ? occurrences.find((e) => e.id === id && e.occurrence === occurrence)
          : null,
      source = original || event;
    const baseDay = day || source?.startDate || focus,
      idForCreate = uid();
    const localStart = source?.localStart || baseDay + "T09:00",
      localEnd = source?.localEnd || baseDay + "T10:00";
    modal(
      event ? "일정 수정" : "새 일정",
      field("일정 제목", "title", source?.title) +
        pageSelect(source?.page || selected || data.pages[0]?.id) +
        `<label class="field">시간대<select name="timezone">${timezoneOptions(source?.timezone || zone)}</select></label><label class="check-line"><input type="checkbox" name="allDay" ${source?.allDay ? "checked" : ""}> 종일 (종료 날짜 제외)</label>` +
        `<div id="event-timed" class="field-row">${field("시작", "localStart", localStart.slice(0, 19), "datetime-local")}${field("종료", "localEnd", localEnd.slice(0, 19), "datetime-local")}</div><div id="event-all-day" class="field-row">${field("시작 날짜", "startDate", source?.startDate || baseDay, "date")}${field("종료 날짜 (미포함)", "endDate", source?.endDate && source.endDate > source.startDate ? source.endDate : add(baseDay, 1), "date")}</div>` +
        `<div class="field-row"><label class="field">반복<select name="frequency">${["NONE", "DAILY", "WEEKLY", "MONTHLY"].map((v, i) => `<option value="${v}" ${(event?.frequency || "NONE") === v ? "selected" : ""}>${["없음", "매일", "매주", "매월"][i]}</option>`).join("")}</select></label>${field("반복 간격", "interval", event?.interval || 1, "number")}</div><div class="field-row">${field("반복 종료일 (선택)", "until", event?.until || "", "date", false)}${field("반복 횟수 (0=제한 없음)", "count", event?.count || 0, "number")}</div><label class="field">사전 알림<select name="remindMinutes">${leads(source?.remindMinutes ?? 15)}</select></label>` +
        (event
          ? `<label class="field">수정·삭제 범위<select name="scope"><option value="all">전체 일정 / 전체 반복</option>${event.frequency !== "NONE" && occurrence ? '<option value="single" selected>이 발생만</option><option value="following">이 발생 및 이후 일정</option>' : ""}</select></label>`
          : "") +
        '<p class="quiet">이후 수정은 선택한 원래 발생일부터 적용하고 이후 개별 예외를 초기화합니다. 이전 발생/예외는 유지합니다. 반복/시각 전체 변경은 개별 예외를 초기화합니다. 매월 말일 조정, 존재하지 않는 반복 시각은 다음 유효 시각, 중복 시각은 첫 번째 시각을 사용합니다.</p>' +
        (event ? button("일정 삭제", "delete-event-" + id, "danger-text") : ""),
      async (form) => {
        const body = Object.fromEntries(form);
        body.allDay = form.get("allDay") === "on";
        for (const k of ["interval", "count", "remindMinutes"])
          body[k] = Number(body[k]);
        if (event) {
          body.revision = event.revision;
          body.occurrence =
            occurrence || event.firstOccurrence || event.startDate;
          if (body.scope === "following") body.newId = idForCreate;
        } else body.id = idForCreate;
        await change(
          event ? "/api/events/" + id : "/api/events",
          event ? "PATCH" : "POST",
          body,
        );
        shell();
      },
    );
    const touched = new Set();
    for (const input of $("#modal-form").querySelectorAll("input,select")) {
      const remember = () => touched.add(input.name);
      input.addEventListener("input", remember);
      input.addEventListener("change", remember);
    }
    const toggle = () => {
      const all = $("#modal [name=allDay]").checked;
      if (all && !touched.has("endDate")) {
        const start = $("#modal [name=startDate]").value;
        const end = $("#modal [name=endDate]");
        if (start && end.value <= start) end.value = add(start, 1);
      }
      $("#event-timed").hidden = all;
      $("#event-all-day").hidden = !all;
      for (const el of $("#event-timed").querySelectorAll("input"))
        el.disabled = all;
      for (const el of $("#event-all-day").querySelectorAll("input"))
        el.disabled = !all;
    };
    if (event && occurrence) {
      $("#modal [name=scope]").onchange = () => {
        const scope = $("#modal [name=scope]").value;
        const anchor = event.startDate,
          day = scope === "following" ? occurrence : anchor;
        const span = Math.round(
          (date(event.endDate) - date(anchor)) / 86400000,
        );
        const defaults = {
          localStart: day + event.localStart.slice(10),
          localEnd: add(day, span) + event.localEnd.slice(10),
          startDate: day,
          endDate: add(day, span),
          count: event.count,
          frequency: event.frequency,
          interval: event.interval,
          until: event.until,
        };
        const basis = scope === "single" ? source : event;
        for (const name of [
          "title",
          "page",
          "timezone",
          "allDay",
          "remindMinutes",
        ])
          defaults[name] = basis[name];
        if (scope === "single") {
          for (const name of ["localStart", "localEnd", "startDate", "endDate"])
            defaults[name] = source[name];
        }
        if (scope === "following" && event.count) {
          const index = (value) =>
            event.frequency === "MONTHLY"
              ? ((Number(value.slice(0, 4)) - Number(anchor.slice(0, 4))) * 12 +
                  Number(value.slice(5, 7)) -
                  Number(anchor.slice(5, 7))) /
                event.interval
              : Math.round((date(value) - date(anchor)) / 86400000) /
                (event.interval * (event.frequency === "WEEKLY" ? 7 : 1));
          defaults.count =
            event.count -
            (index(occurrence) - index(event.firstOccurrence || anchor));
        }
        for (const [name, value] of Object.entries(defaults))
          if (!touched.has(name)) {
            const input = $("#modal [name=" + name + "]");
            if (input.type === "checkbox") input.checked = value === true;
            else input.value = value;
          }
        toggle();
      };
    }
    $("#modal [name=allDay]").onchange = toggle;
    toggle();
    for (const el of $("#event-timed").querySelectorAll("input")) el.step = "1";
    if (event)
      $("#modal [data-action^=delete-event-]").onclick = async (e) => {
        e.stopPropagation();
        try {
          const scope = $("#modal [name=scope]").value;
          await change("/api/events/" + id, "DELETE", {
            revision: event.revision,
            scope,
            occurrence: occurrence || event.firstOccurrence || event.startDate,
          });
          $("#modal").close();
          shell();
        } catch (error) {
          $("#modal-error").textContent = error.message;
        }
      };
  };
  function shift(direction) {
    if (mode === "month") {
      const d = date(focus);
      d.setUTCDate(1);
      d.setUTCMonth(d.getUTCMonth() + direction);
      focus = iso(d);
    } else focus = add(focus, direction * (mode === "week" ? 7 : 1));
    renderContent();
  }
  actions["prev-month"] = () => shift(-1);
  actions["next-month"] = () => shift(1);
  actions["today-month"] = () => {
    focus = dayInZone(new Date());
    renderContent();
  };
  actions["calendar-retry"] = () => {
    failedKey = "";
    renderContent();
  };
  actions["new-event"] = () => eventForm(focus);
  const oldNotifications = notificationsView;
  notificationsView = () => {
    notificationsNeedRender = false;
    if (!me) return oldNotifications();
    const filtered = data.notifications.filter(
      (n) =>
        (noteFilter !== "unread" || !n.read) &&
        (noteKind === "all" || n.kind === noteKind),
    );
    return (
      heading(
        "INBOX",
        "알림 센터",
        "예약한 일정·업무의 알림을 확인하세요.",
        button("모두 읽음", "read-all", "subtle", "check") +
          button("예약 상태", "reminder-status", "subtle"),
      ) +
      `<section class="card notification-list"><div class="notification-controls"><select id="notification-filter" aria-label="알림 읽음 필터"><option value="all">전체</option><option value="unread" ${noteFilter === "unread" ? "selected" : ""}>미확인</option></select><select id="notification-kind" aria-label="알림 유형"><option value="all">모든 유형</option>${[
        ["calendar-reminder", "일정"],
        ["task-reminder", "업무"],
        ["activity", "활동"],
      ]
        .map(
          ([v, label]) =>
            `<option value="${v}" ${noteKind === v ? "selected" : ""}>${label}</option>`,
        )
        .join(
          "",
        )}</select><label><input id="notification-privacy" type="checkbox" ${data.settings?.notificationPrivacy !== false ? "checked" : ""}> 알림 제목 일반화</label></div>${filtered.map((n) => `<div class="notification ${n.read ? "" : "unread"}"><span class="activity-icon purple">${icon("bell")}</span><button data-notification="${n.id}"><strong>${escapeHtml(n.title)}</strong><p>${escapeHtml(n.text)}</p><small>${n.time ? escapeHtml(new Date(n.time).toLocaleString("ko-KR")) : "기록 시각 없음"}</small></button>${n.canSnooze ? `<button class="subtle" data-snooze="${n.id}">다시 알림</button>` : ""}${n.read ? "" : '<span class="unread-dot"></span>'}</div>`).join("") || empty("bell", "새로운 알림이 없어요", "서버가 예약한 알림을 이곳에 전달합니다.")}</section>`
    );
  };
  actions["read-all"] = async () => {
    if (!me) {
      data.notifications.forEach((n) => (n.read = true));
      changed();
      shell();
      return;
    }
    await request("/api/notifications/read-all", {
      method: "POST",
      body: "{}",
    });
    data.notifications = await request("/api/notifications");
    shell();
  };
  actions["reminder-status"] = async () => {
    const jobs = await request("/api/reminders");
    const labels = {
      PENDING: "전달 대기",
      DELIVERED: "전달 완료",
      INHERITED: "이전 구간에서 전달됨",
      CANCELLED: "취소",
      FAILED: "실패",
      EXPIRED: "만료",
    };
    modal(
      "예약 알림 상태",
      '<p class="quiet">실패는 최대 5회 재시도합니다. 이미 전달한 발생은 중복 전달하지 않습니다.</p>' +
        jobs
          .slice(-500)
          .map(
            (j) =>
              `<div class="history-row"><span>${j.type === "event" ? "일정" : "업무"} · ${escapeHtml(j.occurrence)}<small>${escapeHtml(new Date(j.scheduled).toLocaleString("ko-KR"))} · ${labels[j.state] || escapeHtml(j.state)} · 실패 횟수 ${j.attempts}</small></span>${j.state === "FAILED" ? `<button type="button" data-retry-reminder="${j.id}">재시도</button>` : ""}</div>`,
          )
          .join("") +
        (jobs.length ? "" : "<p>예약된 알림이 없습니다.</p>"),
      null,
    );
  };
  document.addEventListener("click", async (e) => {
    const modeButton = e.target.closest("[data-cal-mode]");
    if (modeButton) {
      mode = modeButton.dataset.calMode;
      renderContent();
      return;
    }
    const snooze = e.target.closest("[data-snooze]");
    if (snooze) {
      const id = snooze.dataset.snooze,
        requestId = uid();
      modal(
        "다시 알림",
        '<label class="field">언제 다시 알려드릴까요?<select name="minutes">' +
          [
            [5, "5분 후"],
            [10, "10분 후"],
            [30, "30분 후"],
            [60, "1시간 후"],
            [1440, "하루 후"],
          ]
            .map(([v, label]) => `<option value="${v}">${label}</option>`)
            .join("") +
          "</select></label>",
        async (form) => {
          await request("/api/notifications/" + id + "/snooze", {
            method: "POST",
            body: JSON.stringify({
              minutes: Number(form.get("minutes")),
              requestId,
            }),
          });
          data.notifications = await request("/api/notifications");
          shell();
        },
        "예약",
      );
      return;
    }
    const retry = e.target.closest("[data-retry-reminder]");
    if (retry) {
      try {
        await request(
          "/api/reminders/" + retry.dataset.retryReminder + "/retry",
          { method: "POST", body: "{}" },
        );
        actions["reminder-status"]();
      } catch (error) {
        toast(error.message);
      }
    }
  });
  document.addEventListener("change", (e) => {
    if (e.target.id === "calendar-zone") {
      zone = e.target.value;
      renderContent();
    }
    if (e.target.id === "notification-filter") {
      noteFilter = e.target.value;
      renderContent();
    }
    if (e.target.id === "notification-kind") {
      noteKind = e.target.value;
      renderContent();
    }
    if (e.target.id === "notification-privacy") {
      data.settings ||= {};
      data.settings.notificationPrivacy = e.target.checked;
      if (e.target.checked)
        data.notifications = data.notifications.map((n) => ({
          ...n,
          title:
            n.kind === "calendar-reminder"
              ? "일정 알림"
              : n.kind === "task-reminder"
                ? "업무 알림"
                : "워크스페이스 알림",
          text: "새로운 알림이 있습니다.",
        }));
      changed();
      flushChanges()
        .then(() => request("/api/notifications"))
        .then((notes) => {
          data.notifications = notes;
          if (view === "notifications") renderContent();
        })
        .catch((error) => toast(error.message));
    }
  });
  window.DIMReminderFields = (task) =>
    `<div class="field-row"><label class="field">마감 알림<select name="remindMinutes">${leads(task?.remindMinutes ?? -1)}</select></label>${field("마감 기준 시각", "reminderTime", task?.reminderTime || "09:00", "time")}</div><label class="field">알림 시간대<select name="timezone">${timezoneOptions(task?.timezone || zone)}</select></label>`;
  let polling = false;
  setInterval(async () => {
    if (polling || !me || data.notificationProtocol !== 2 || document.hidden)
      return;
    const owner = me.id;
    polling = true;
    try {
      const notes = await request("/api/notifications");
      if (me?.id !== owner) return;
      const different =
        JSON.stringify(notes) !== JSON.stringify(data.notifications);
      data.notifications = notes;
      if (different) notificationsNeedRender = true;
      const button = $(".notification-button");
      if (button) {
        $("i", button)?.remove();
        if (notes.some((n) => !n.read))
          button.insertAdjacentHTML("beforeend", "<i></i>");
      }
      if (
        notificationsNeedRender &&
        view === "notifications" &&
        !$("#modal").open &&
        (document.activeElement === $("#content") ||
          !$("#content").contains(document.activeElement))
      )
        renderContent();
    } catch (error) {
    } finally {
      polling = false;
    }
  }, 15000);
})();
