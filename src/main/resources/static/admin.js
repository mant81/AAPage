"use strict";
(() => {
  let state = null,
    panel = "overview",
    overview = null,
    statistics = null,
    accounts = { items: [], next: "" },
    audits = { items: [], next: null },
    loading = false,
    loadGeneration = 0,
    error = "",
    epoch = 0,
    query = "",
    status = "",
    after = "",
    cursor = null;
  const actionNames = {
    ADMIN_ENROLL_STARTED: "인증앱 등록 시작",
    ADMIN_MFA_CONFIRMED: "인증앱 등록 확인",
    ADMIN_STEP_UP: "관리자 추가 인증",
    ADMIN_STEP_DOWN: "관리자 잠금",
    ADMIN_AUTH_REJECTED: "관리자 인증 거부",
    ADMIN_RECOVERY_USED: "복구 코드 사용",
    ADMIN_RECOVERY_RENEWED: "복구 코드 재발급",
    ADMIN_USER_SUSPENDED: "회원 정지",
    ADMIN_USER_REACTIVATED: "회원 재활성화",
    ADMIN_USERS_READ: "회원 목록 조회",
    ADMIN_OVERVIEW_READ: "운영 현황 조회",
    ADMIN_STATISTICS_READ: "운영 통계 조회",
    ADMIN_AUDIT_READ: "운영 감사 조회",
  };
  const reasonNames = {
    ACCOUNT_REVIEW: "계정 검토",
    USER_REQUEST: "회원 요청",
    ABUSE_REVIEW: "신고/이상 이용 검토",
    SECURITY_INCIDENT: "보안 사고 대응",
  };
  const yes = (v) => v === true || v === 1;
  const when = (v) => (v ? new Date(v).toLocaleString("ko-KR") : "기록 없음");
  const allowed = () => !!me?.operator;
  function clearForm() {
    const form = $("#modal [data-admin-form]");
    if (!form) return;
    for (const input of form.querySelectorAll("input,textarea")) {
      input.value = "";
      input.defaultValue = "";
      input.removeAttribute("value");
    }
    for (const image of form.querySelectorAll("img"))
      image.removeAttribute("src");
    form.replaceChildren();
    $("#modal").close();
  }
  const clearData = () => {
    overview = null;
    statistics = null;
    accounts = { items: [], next: "" };
    audits = { items: [], next: null };
  };
  window.DIMAdminReset = () => {
    epoch++;
    loadGeneration++;
    state = null;
    loading = false;
    error = "";
    query = status = after = "";
    cursor = null;
    clearData();
    clearForm();
  };
  function adminModal(title, body, submit, label = "확인", cleanup = () => {}) {
    let completed = false;
    modal(
      title,
      body,
      submit
        ? async (data) => {
            await submit(data);
            completed = true;
          }
        : null,
      label,
    );
    const form = $("#modal-form"),
      dialog = $("#modal");
    form.dataset.adminForm = "true";
    form.autocomplete = "off";
    const clear = () => {
      if (dialog.open && form.isConnected) return;
      if (!completed && form.isConnected) {
        epoch++;
        loadGeneration++;
        loading = false;
      }
      for (const input of form.querySelectorAll("input,textarea")) {
        input.value = "";
        input.defaultValue = "";
        input.removeAttribute("value");
      }
      for (const img of form.querySelectorAll("img"))
        img.removeAttribute("src");
      form.replaceChildren();
      cleanup();
      dialog.removeEventListener("close", clear);
    };
    dialog.addEventListener("close", clear);
    for (const input of form.querySelectorAll("input[name=password]")) {
      input.minLength = 12;
      input.maxLength = 128;
      input.autocomplete = "current-password";
    }
    for (const input of form.querySelectorAll("input[name=code]")) {
      input.inputMode = "numeric";
      input.pattern = "[0-9]{6}";
      input.minLength = input.maxLength = 6;
      input.autocomplete = "one-time-code";
    }
  }
  function check(ticket, owner) {
    if (ticket !== epoch || me?.id !== owner || !allowed() || document.hidden)
      throw new Error("관리자 표시 상태가 변경되었습니다. 다시 확인하세요.");
  }
  async function load() {
    if (!allowed() || loading) return;
    const ticket = epoch,
      owner = me.id,
      requestGeneration = ++loadGeneration;
    loading = true;
    error = "";
    if (view === "admin") renderContent();
    try {
      const current = await request("/api/admin/auth");
      check(ticket, owner);
      state = current;
      clearData();
      if (current.verified) {
        const selectedPanel = panel;
        let result;
        if (selectedPanel === "overview")
          result = await request("/api/admin/overview");
        else if (selectedPanel === "statistics")
          result = await request("/api/admin/statistics");
        else if (selectedPanel === "users")
          result = await request(
            "/api/admin/users?" +
              new URLSearchParams({ q: query, status, after }),
          );
        else
          result = await request(
            "/api/admin/audit?" +
              new URLSearchParams(
                cursor ? { before: cursor.time, beforeId: cursor.id } : {},
              ),
          );
        check(ticket, owner);
        if (selectedPanel === "overview") overview = result;
        else if (selectedPanel === "statistics") statistics = result;
        else if (selectedPanel === "users") accounts = result;
        else audits = result;
      }
    } catch (e) {
      if (ticket !== epoch || me?.id !== owner) return;
      clearData();
      error = e.message;
      if (e.status === 401) {
        state = null;
        authExpired = true;
        me = null;
        csrf = null;
        lockVault();
        updateSaved("세션 만료 · 내보내기 필요");
        showExpiredSession();
      } else if (e.status === 403) state = null;
    } finally {
      if (ticket === epoch && requestGeneration === loadGeneration) {
        loading = false;
        if (view === "admin") renderContent();
      }
    }
  }
  const refreshButton = () => button("새로고침", "admin-refresh", "subtle");
  window.DIMAdminView = () => {
    if (!allowed())
      return heading("OPERATIONS", "운영 관리자", "운영자 권한이 필요합니다.");
    const controls = state?.verified
      ? button("인증앱 교체", "admin-enroll", "subtle") +
        button("복구 코드 재발급", "admin-renew-recovery", "subtle") +
        button("관리자 잠금", "admin-lock", "subtle")
      : refreshButton();
    let html = heading(
      "OPERATIONS",
      "운영 관리",
      "사용자 상태와 서비스 운영 정보를 관리합니다.",
      controls,
    );
    if (error)
      html +=
        '<p class="admin-error" role="alert">' + escapeHtml(error) + "</p>";
    if (!state)
      return (
        html +
        '<section class="card admin-card">' +
        (loading
          ? '<p role="status">관리자 인증 상태를 확인하고 있습니다.</p>'
          : "<p>접근 상태를 다시 확인해 주세요.</p>" + refreshButton()) +
        "</section>"
      );
    if (!state.verified) {
      html +=
        '<section class="card admin-card"><h2>관리자 ' +
        (state.enrolled ? "추가 인증" : "인증앱 등록") +
        '</h2><p class="quiet">개인 계정 로그인과 별도로 확인하며 추가 인증은 10분 동안 유효합니다.</p>';
      if (!state.keyConfigured)
        html +=
          "<p>관리자 인증 키가 아직 설정되지 않았습니다. 지정 운영 담당자의 설정이 필요합니다.</p>";
      else if (state.enrolled)
        html +=
          button("추가 인증", "admin-verify", "primary") +
          '<p class="quiet">인증앱 번호 또는 보관한 일회용 복구 코드를 사용하세요. 같은 인증앱 번호는 다시 사용할 수 없습니다.</p>';
      else html += button("인증앱 등록 시작", "admin-enroll", "primary");
      if (state.pending)
        html += button("등록 확인 계속", "admin-confirm-pending", "subtle");
      if (state.lockedUntil > Date.now())
        html += "<p>추가 인증 제한: " + when(state.lockedUntil) + "까지</p>";
      return html + "</section>";
    }
    html +=
      '<div class="admin-toolbar"><div>' +
      [
        ["overview", "운영 현황"],
        ["statistics", "운영 통계"],
        ["users", "사용자 상태"],
        ["audit", "운영 감사"],
      ]
        .map(
          ([key, label]) =>
            '<button type="button" data-admin-panel="' +
            key +
            '" aria-pressed="' +
            (panel === key) +
            '">' +
            label +
            "</button>",
        )
        .join("") +
      "</div><span>추가 인증 만료 " +
      when(state.expiresAt) +
      "</span>" +
      refreshButton() +
      "</div>";
    if (loading)
      return html + '<p role="status">운영 정보를 확인하고 있습니다.</p>';
    if (panel === "overview" && overview) {
      const boxes = [
        ["전체 회원", overview.users],
        ["활성", overview.active],
        ["정지", overview.suspended],
        ["알림 대기", overview.pending],
        ["지연 알림", overview.overdue],
        ["실패 알림", overview.failed],
      ];
      html +=
        '<div class="admin-metrics">' +
        boxes
          .map(
            ([label, value]) =>
              '<section class="card"><h2>' +
              label +
              "</h2><strong>" +
              escapeHtml(value) +
              "</strong></section>",
          )
          .join("") +
        '</div><section class="card admin-card"><h2>서비스 상태</h2><dl><dt>DB 스키마</dt><dd>' +
        escapeHtml(overview.schemaVersion) +
        "</dd><dt>메일 모드</dt><dd>" +
        escapeHtml(overview.mailMode) +
        "</dd><dt>알림 작업 설정</dt><dd>" +
        (overview.remindersConfigured ? "사용" : "해제") +
        "</dd><dt>최근 작업 실행</dt><dd>" +
        when(overview.worker.lastRun) +
        "</dd><dt>최근 성공 실행</dt><dd>" +
        when(overview.worker.lastSuccess) +
        "</dd><dt>현재 프로세스의 실행/실패 횟수</dt><dd>" +
        overview.worker.runs +
        " / " +
        overview.worker.failedRuns +
        "</dd><dt>운영 백업</dt><dd>" +
        escapeHtml(
          {
            NOT_CONFIGURED: "미설정",
            NOT_READY: "첫 실행 대기",
            RUNNING: "진행 중",
            HEALTHY: "최근 사본 정상",
            STALE: "사본 갱신 지연",
            FAILED: "작업 실패",
          }[overview.backupStatus] || "상태 확인 필요",
        ) +
        "</dd><dt>최근 전체 사본</dt><dd>" +
        when(overview.backup?.lastFull) +
        "</dd><dt>최근 삭제 원장 사본</dt><dd>" +
        when(overview.backup?.lastLedger) +
        "</dd><dt>페이지 저장 성공 / 서버 오류</dt><dd>" +
        escapeHtml(overview.requests?.pageSaves ?? 0) +
        " / " +
        escapeHtml(overview.requests?.pageSaveErrors ?? 0) +
        "</dd><dt>페이지 충돌 / 인증 거부</dt><dd>" +
        escapeHtml(overview.requests?.pageConflicts ?? 0) +
        " / " +
        escapeHtml(overview.requests?.pageDenied ?? 0) +
        "</dd><dt>최근 저장 응답 p95</dt><dd>" +
        (overview.requests?.saveResponseP95Ms == null
          ? "측정 전"
          : escapeHtml(overview.requests.saveResponseP95Ms) + "ms") +
        '</dd></dl><p class="quiet">작업 실행 기록은 현재 프로세스 기준입니다. 독립 매체와 복구 후보의 검토는 별도 운영 절차입니다.</p></section>';
    } else if (panel === "statistics") {
      const labels = {
        pushSubscriptions: "푸시 연결",
        pushPending: "푸시 전달 대기",
        pushFailed: "푸시 전달 실패",
        pages: "활성 페이지",
        trashedPages: "휴지통 페이지",
        templates: "개인 템플릿",
        attachments: "암호화 첨부",
        attachmentBytes: "첨부 암호문 바이트",
        acceptedShares: "수락된 공유",
        mfaMembers: "회원 MFA 사용",
        pendingDeletion: "탈퇴 대기",
      };
      html +=
        '<section class="card admin-card"><h2>서비스 사용 집계</h2><dl>' +
        Object.entries(statistics?.footprint || {})
          .map(
            ([key, value]) =>
              "<dt>" +
              escapeHtml(labels[key] || key) +
              "</dt><dd>" +
              escapeHtml(value) +
              "</dd>",
          )
          .join("") +
        '</dl><p>회원 콘텐츠와 비밀값은 집계에 포함하지 않습니다.</p></section><section class="card admin-card"><h2>최근 7일 (UTC)</h2><div class="admin-table-wrap"><table><thead><tr><th scope="col">날짜</th><th scope="col">가입</th><th scope="col">페이지 버전 생성</th><th scope="col">회원 MFA 실패</th></tr></thead><tbody>' +
        (statistics?.days || [])
          .map(
            (day) =>
              "<tr><td>" +
              escapeHtml(day.date) +
              "</td><td>" +
              escapeHtml(day.registrations) +
              "</td><td>" +
              escapeHtml(day.pageVersions) +
              "</td><td>" +
              escapeHtml(day.mfaRejected) +
              "</td></tr>",
          )
          .join("") +
        "</tbody></table></div><p>현재 보존된 DB 기록의 집계입니다. 삭제·보존 정책에 따라 과거 합계도 달라질 수 있습니다.</p></section>";
    } else if (panel === "users") {
      html +=
        '<section class="card admin-card"><h2>회원 상태</h2><form id="admin-user-search"><label>회원 검색<input name="q" maxlength="200" value="' +
        escapeHtml(query) +
        '" placeholder="이메일 또는 이름"></label><label>상태<select name="status">' +
        [
          ["", "전체"],
          ["ACTIVE", "활성"],
          ["SUSPENDED", "정지"],
          ["DELETED", "탈퇴 상태"],
          ["DELETION_PENDING", "탈퇴 대기"],
        ]
          .map(
            ([v, label]) =>
              '<option value="' +
              v +
              '" ' +
              (v === status ? "selected" : "") +
              ">" +
              label +
              "</option>",
          )
          .join("") +
        '</select></label><button type="submit">검색</button></form><div class="admin-table-wrap"><table><thead><tr><th scope="col">이름</th><th scope="col">이메일</th><th scope="col">이메일 인증</th><th scope="col">상태</th><th scope="col">관리</th></tr></thead><tbody>' +
        accounts.items
          .map(
            (user, index) =>
              "<tr><td>" +
              escapeHtml(user.name) +
              "</td><td>" +
              escapeHtml(user.email) +
              "</td><td>" +
              (user.verifiedAt ? "인증됨" : "미인증") +
              "</td><td>" +
              escapeHtml(user.status) +
              "</td><td>" +
              (yes(user.operator) || user.id === me.id
                ? "운영자 별도 관리"
                : ["DELETED", "DELETION_PENDING"].includes(user.status)
                  ? "변경 불가"
                  : '<button type="button" data-admin-user="' +
                    index +
                    '">' +
                    (user.status === "SUSPENDED" ? "재활성화" : "정지") +
                    "</button>") +
              "</td></tr>",
          )
          .join("") +
        "</tbody></table></div>" +
        (!accounts.items.length ? "<p>조회한 회원이 없습니다.</p>" : "") +
        (accounts.next
          ? button("다음 25명", "admin-users-next", "subtle")
          : "") +
        "</section>";
    } else if (panel === "audit") {
      html +=
        '<section class="card admin-card"><h2>운영 감사</h2><p class="quiet">본문·암호·인증번호를 기록하지 않는 운영 이벤트입니다.</p><div class="admin-table-wrap"><table><thead><tr><th scope="col">시각</th><th scope="col">동작</th><th scope="col">실행자</th><th scope="col">대상</th><th scope="col">결과/사유</th></tr></thead><tbody>' +
        audits.items
          .map(
            (row) =>
              "<tr><td>" +
              when(row.time) +
              "</td><td>" +
              escapeHtml(actionNames[row.action] || row.action) +
              "</td><td>" +
              escapeHtml(row.actor) +
              "</td><td>" +
              escapeHtml(row.target || "—") +
              "</td><td>" +
              escapeHtml(row.outcome) +
              " " +
              escapeHtml(reasonNames[row.reason] || "") +
              "</td></tr>",
          )
          .join("") +
        "</tbody></table></div>" +
        (audits.next ? button("이전 기록", "admin-audit-next", "subtle") : "") +
        "</section>";
    }
    return html;
  };
  window.DIMAdminOnRender = () => {
    if (view !== "admin" || !allowed()) return;
    const form = $("#admin-user-search");
    if (form)
      form.onsubmit = (event) => {
        event.preventDefault();
        query = new FormData(form).get("q");
        status = new FormData(form).get("status");
        after = "";
        load();
      };
    if (!state && !loading && !error) load();
  };
  function showCodes(codes) {
    let values = [...codes];
    adminModal(
      "관리자 복구 코드 보관",
      '<p class="quiet">한 번만 표시합니다. 인증앱과 다른 안전한 곳에 보관하세요. 창을 닫거나 탭을 숨기면 지웁니다.</p><label class="field">일회용 복구 코드<textarea id="admin-recovery-codes" readonly rows="10">' +
        escapeHtml(values.join("\n")) +
        "</textarea></label>",
      () => {},
      "안전한 곳에 보관했습니다",
      () => {
        values = [];
      },
    );
  }
  async function confirmCode(form) {
    return request("/api/admin/auth/confirm", {
      method: "POST",
      body: JSON.stringify({ code: form.get("code") }),
    });
  }
  function showEnrollment(setup = null) {
    const ticket = epoch,
      owner = me?.id;
    let details = setup;
    const body = details
      ? '<p class="quiet">인증앱에서 QR을 스캔하거나 등록 키를 입력하세요. 5분 안에 표시되는 번호로 확인합니다.</p><div id="admin-qr" role="status">QR을 준비하고 있습니다.</div>' +
        field("인증앱 등록 키", "seed", details.secret, "text", false)
      : '<p class="quiet">현재 세션에서 시작한 등록의 인증앱 번호를 입력하세요.</p>';
    adminModal(
      "관리자 인증앱 확인",
      body + field("인증앱 6자리 번호", "code"),
      async (form) => {
        check(ticket, owner);
        const result = await confirmCode(form);
        check(ticket, owner);
        await load();
        setTimeout(() => {
          if (ticket === epoch && me?.id === owner && !document.hidden)
            showCodes(result.recoveryCodes);
        }, 0);
      },
      "등록 확인",
      () => {
        if (details) {
          details.secret = "";
          details.uri = "";
        }
        details = null;
      },
    );
    const seed = $("#modal [name=seed]");
    if (seed) seed.readOnly = true;
    if (details) {
      const form = $("#modal-form"),
        uri = details.uri;
      window
        .DIMAdminQR(uri)
        .then((data) => {
          if (
            form.isConnected &&
            $("#modal").open &&
            ticket === epoch &&
            me?.id === owner &&
            !document.hidden
          ) {
            const img = document.createElement("img");
            img.src = data;
            img.alt = "DIMPage 관리자 인증앱 등록 QR";
            $("#admin-qr").replaceChildren(img);
          }
        })
        .catch(() => {
          if (form.isConnected && $("#admin-qr"))
            $("#admin-qr").textContent = "등록 키를 인증앱에 직접 입력하세요.";
        });
    }
  }
  actions["admin-refresh"] = () => {
    error = "";
    load();
  };
  actions["admin-enroll"] = () => {
    const ticket = epoch,
      owner = me?.id;
    adminModal(
      state?.enrolled ? "관리자 인증앱 교체" : "관리자 인증앱 등록",
      field("로그인 비밀번호 확인", "password", "", "password") +
        '<p class="quiet">새 인증앱 코드 확인 후에 교체합니다. 기존 앱은 확인 전까지 유지됩니다.</p>',
      async (form) => {
        check(ticket, owner);
        const setup = await request("/api/admin/auth/enroll", {
          method: "POST",
          body: JSON.stringify({ password: form.get("password") }),
        });
        check(ticket, owner);
        setTimeout(() => {
          if (ticket === epoch && me?.id === owner && !document.hidden)
            showEnrollment(setup);
        }, 0);
      },
    );
  };
  actions["admin-confirm-pending"] = () => showEnrollment();
  actions["admin-verify"] = () => {
    const ticket = epoch,
      owner = me?.id;
    adminModal(
      "관리자 추가 인증",
      field("로그인 비밀번호", "password", "", "password") +
        '<label class="field">인증 방법<select id="admin-factor" name="method"><option value="totp">인증앱 번호</option><option value="recovery">일회용 복구 코드</option></select></label><div id="admin-code-field">' +
        field("인증앱 6자리 번호", "code") +
        '</div><div id="admin-recovery-field" hidden>' +
        field("복구 코드", "recovery", "", "password", false) +
        '</div><p class="quiet">이미 사용한 인증앱 번호는 다시 사용할 수 없습니다. 다음 번호 또는 미사용 복구 코드를 입력하세요.</p>',
      async (form) => {
        check(ticket, owner);
        const method = form.get("method");
        await request("/api/admin/auth/verify", {
          method: "POST",
          body: JSON.stringify({
            password: form.get("password"),
            [method === "recovery" ? "recovery" : "code"]: form.get(
              method === "recovery" ? "recovery" : "code",
            ),
          }),
        });
        check(ticket, owner);
        await load();
      },
      "추가 인증",
    );
    $("#admin-factor").onchange = (event) => {
      const recovery = event.target.value === "recovery";
      $("#admin-code-field").hidden = recovery;
      $("#admin-recovery-field").hidden = !recovery;
      $("#modal [name=code]").required = !recovery;
      $("#modal [name=recovery]").required = recovery;
    };
  };
  actions["admin-renew-recovery"] = () => {
    const ticket = epoch,
      owner = me?.id;
    adminModal(
      "관리자 복구 코드 재발급",
      field("로그인 비밀번호", "password", "", "password") +
        field("사용하지 않은 현재 인증앱 번호", "code") +
        '<p class="quiet">재발급하면 이전 복구 코드는 사용할 수 없습니다.</p>',
      async (form) => {
        check(ticket, owner);
        const result = await request("/api/admin/auth/recovery-codes", {
          method: "POST",
          body: JSON.stringify({
            password: form.get("password"),
            code: form.get("code"),
          }),
        });
        check(ticket, owner);
        await load();
        setTimeout(() => {
          if (ticket === epoch && me?.id === owner && !document.hidden)
            showCodes(result.recoveryCodes);
        }, 0);
      },
    );
  };
  actions["admin-lock"] = async () => {
    await request("/api/admin/auth/lock", { method: "POST", body: "{}" });
    window.DIMAdminReset();
    if (view === "admin") renderContent();
  };
  actions["admin-users-next"] = () => {
    after = accounts.next;
    load();
  };
  actions["admin-audit-next"] = () => {
    cursor = audits.next;
    load();
  };
  document.addEventListener("click", (event) => {
    const tab = event.target.closest("[data-admin-panel]");
    if (tab) {
      if (loading) return;
      panel = tab.dataset.adminPanel;
      after = "";
      cursor = null;
      load();
      return;
    }
    const button = event.target.closest("[data-admin-user]");
    if (!button) return;
    const user = accounts.items[Number(button.dataset.adminUser)],
      ticket = epoch,
      owner = me?.id;
    if (!user) return;
    const desired = user.status === "SUSPENDED" ? "ACTIVE" : "SUSPENDED";
    adminModal(
      desired === "SUSPENDED" ? "회원 이용 정지" : "회원 재활성화",
      "<p>" +
        escapeHtml(user.name) +
        " · " +
        escapeHtml(user.email) +
        '</p><p class="quiet">정지는 데이터와 이메일 인증을 보존하고 기존 로그인을 종료합니다. 재활성화 후에도 다시 로그인해야 합니다.</p><label class="field">처리 사유<select name="reason">' +
        Object.entries(reasonNames)
          .map(
            ([key, label]) =>
              '<option value="' + key + '">' + label + "</option>",
          )
          .join("") +
        "</select></label>" +
        field("운영자 로그인 비밀번호 확인", "password", "", "password"),
      async (form) => {
        check(ticket, owner);
        await request("/api/admin/users/" + user.id + "/status", {
          method: "PATCH",
          body: JSON.stringify({
            status: desired,
            revision: user.revision,
            reason: form.get("reason"),
            password: form.get("password"),
          }),
        });
        check(ticket, owner);
        await load();
        toast("회원 상태를 변경하고 감사 기록에 남겼습니다.");
      },
      desired === "SUSPENDED" ? "이용 정지" : "재활성화",
    );
  });
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) {
      clearForm();
    } else if (view === "admin" && allowed() && !$("#modal").open) {
      state = null;
      error = "";
      clearData();
      load();
    }
  });
  setInterval(() => {
    if (state?.verified && state.expiresAt <= Date.now()) {
      epoch++;
      state = { ...state, verified: false };
      clearData();
      clearForm();
      error = "관리자 인증 시간이 만료되었습니다. 다시 추가 인증하세요.";
      if (view === "admin") renderContent();
    }
  }, 1000);
})();
