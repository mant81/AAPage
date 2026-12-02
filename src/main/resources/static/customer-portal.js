"use strict";
(() => {
  const api = "/api/customer-portals";
  const states = {
    RECEIVED: "접수",
    IN_PROGRESS: "처리 중",
    NEEDS_CONFIRMATION: "확인 요청",
    COMPLETED: "완료",
  };
  const kinds = { BUG: "오류 (버그)", IMPROVEMENT: "개선 요청", OTHER: "기타" };
  let generation = 0,
    current = null,
    search = "",
    filter = "",
    before = 0,
    requester = "",
    requesterName = "";
  const portalId = () => /^\/portal\/([^/]+)\/?$/.exec(location.pathname)?.[1];
  const url = (id) => api + "/" + encodeURIComponent(id);
  const date = (ms) => new Date(ms).toLocaleDateString("ko-KR");
  const options = (items, selected = "") =>
    Object.entries(items)
      .map(
        ([value, label]) =>
          `<option value="${value}" ${value === selected ? "selected" : ""}>${label}</option>`,
      )
      .join("");
  const permitted = (ticket, owner) =>
    ticket === generation && me?.id === owner;
  window.DIMCustomerPortalReset = () => {
    generation++;
    current = null;
    search = "";
    filter = "";
    before = 0;
    requester = "";
    requesterName = "";
  };
  async function manage(id) {
    const ticket = generation,
      owner = me?.id;
    const [portal, members] = await Promise.all([
      request(url(id)),
      request(url(id) + "/members"),
    ]);
    if (!permitted(ticket, owner)) return;
    modal(
      "고객 초대 · " + escapeHtml(portal.name),
      `<p><a class="text-button" href="/portal/${encodeURIComponent(id)}" target="_blank" rel="noopener">프로젝트 QA 사이트 열기</a></p><p>담당자마다 개인 이메일로 초대하세요. 미가입자는 직접 회원가입·이메일 인증 후 참여하며, 고객이 초대를 수락하면 이 프로젝트 QA를 접수·조회할 수 있습니다.</p>` +
        field("고객 이메일 (한 명)", "email", "", "email", false) +
        '<label class="field">여러 담당자 이메일 (한 줄에 한 명, 최대 50명)<textarea name="emails" rows="5" maxlength="13000"></textarea></label>' +
        `<div class="portal-members">${members.map((m) => `<p><span>${escapeHtml(m.email)} · ${m.state === "ACCEPTED" ? "참여 중" : m.registrationRequired ? "가입 대기" : "초대 중"}</span><button type="button" class="danger-text" data-portal-revoke="${m.id}" data-portal="${id}" aria-label="${escapeHtml(m.email)} 초대 철회">철회</button></p>`).join("") || "<p>초대한 고객이 없습니다.</p>"}</div>`,
      async (form) => {
        await request(url(id) + "/members/bulk", {
          method: "POST",
          body: JSON.stringify({
            emails: [
              form.get("email"),
              ...String(form.get("emails") || "").split(/[\n,;]/),
            ]
              .map((email) => email.trim())
              .filter(Boolean),
          }),
        });
        if (permitted(ticket, owner))
          setTimeout(() => manage(id).catch((e) => toast(e.message)), 0);
      },
      "고객 초대",
    );
  }
  async function home() {
    const ticket = generation,
      owner = me?.id;
    if (!owner) return authModal();
    const portals = await request(api);
    if (!permitted(ticket, owner)) return;
    const projects = data.projects || [];
    const rows = portals
      .map(
        (p) =>
          `<div class="portal-directory-item"><strong>${escapeHtml(p.name)}</strong><span>${p.owner ? "내 프로젝트" : p.state === "ACCEPTED" ? "참여 중" : "초대 수락 대기"}</span>${p.state === "PENDING" ? `<button type="button" class="primary" data-portal-accept="${p.id}">초대 수락</button>` : `<a class="text-button" href="/portal/${p.id}" data-portal-open="${p.id}">QA 사이트 열기</a>`}${p.owner ? `<button type="button" class="subtle" data-portal-manage="${p.id}">고객 관리</button>` : ""}</div>`,
      )
      .join("");
    modal(
      "프로젝트별 고객 QA 포털",
      `<p>초대받은 프로젝트의 QA만 접수·조회할 수 있습니다.</p><div class="portal-directory">${rows || "<p>참여 중인 고객 QA 포털이 없습니다.</p>"}</div>` +
        (projects.length
          ? `<label class="field">포털을 만들 프로젝트<select name="projectId">${projects.map((p) => `<option value="${escapeHtml(p.id)}">${escapeHtml(p.name)}</option>`).join("")}</select></label>`
          : "<p>프로젝트를 만든 후 고객 포털을 개설할 수 있습니다.</p>"),
      projects.length
        ? async (form) => {
            const result = await request(api, {
              method: "POST",
              body: JSON.stringify({ projectId: form.get("projectId") }),
            });
            if (permitted(ticket, owner))
              setTimeout(
                () => manage(result.id).catch((e) => toast(e.message)),
                0,
              );
          }
        : null,
      "포털 만들기",
    );
  }
  actions["customer-portals"] = home;
  actions["portal-logout"] = async () => {
    await request("/api/logout", { method: "POST" });
    endLocalSession();
    authModal();
  };
  async function detail(id) {
    const ticket = generation,
      owner = me?.id,
      portal = current;
    const qa = await request(url(portal.id) + "/qas/" + encodeURIComponent(id));
    if (!permitted(ticket, owner) || current?.id !== portal.id) return;
    modal(
      escapeHtml(qa.number) + " · " + escapeHtml(qa.title),
      `<p>${qa.requester ? "요청자: " + escapeHtml(qa.requester.name) + " (" + escapeHtml(qa.requester.email) + ") · " : ""}${escapeHtml(kinds[qa.kind])} · ${escapeHtml(states[qa.status])}</p><div class="portal-details">${escapeHtml(qa.details)}</div><p>접수 ${date(qa.createdAt)} · 업데이트 ${date(qa.updatedAt)}</p>` +
        (portal.owner
          ? `<label class="field">처리 상태<select name="status">${options(states, qa.status)}</select></label>`
          : ""),
      portal.owner
        ? async (form) => {
            await request(url(portal.id) + "/qas/" + qa.id, {
              method: "PATCH",
              body: JSON.stringify({
                revision: qa.revision,
                status: form.get("status"),
              }),
            });
            if (permitted(ticket, owner)) await render();
          }
        : null,
      "상태 저장",
    );
  }
  function submit() {
    const portal = current,
      ticket = generation,
      owner = me?.id;
    if (!portal) return;
    modal(
      "QA 접수 · " + escapeHtml(portal.name),
      `<p>접수한 내용은 프로젝트 소유자와 이 프로젝트에 참여한 고객에게 표시됩니다.</p><label class="field">유형<select name="kind">${options(kinds)}</select></label>` +
        field("제목", "title") +
        `<label class="field">상세 내용<textarea name="details" required maxlength="10000" rows="6"></textarea></label>`,
      async (form) => {
        const result = await request(url(portal.id) + "/qas", {
          method: "POST",
          body: JSON.stringify(Object.fromEntries(form)),
        });
        if (!permitted(ticket, owner)) return;
        await render();
        toast(result.number + " 접수가 완료되었습니다.");
      },
      "접수하기",
    );
    $("#modal [name=title]").maxLength = 200;
  }
  async function render() {
    const id = portalId(),
      owner = me?.id,
      ticket = ++generation;
    if (!id || !owner) return;
    $("#app").innerHTML =
      '<main class="customer-portal"><p role="status">고객 QA 포털을 불러오는 중입니다.</p></main>';
    try {
      const portal = await request(url(id));
      const list = await request(
        url(id) +
          "/qas?" +
          new URLSearchParams({
            search,
            status: filter,
            before: String(before),
            requester,
          }),
      );
      if (!permitted(ticket, owner) || portalId() !== id) return;
      current = portal;
      $("#app").innerHTML =
        `<main class="customer-portal" id="customer-portal" tabindex="-1"><header class="customer-portal-header"><a class="auth-entry-brand" href="/"><span class="brand-mark" aria-hidden="true"></span>DIMPage 고객 포털</a><div><a href="/" class="text-button">내 워크스페이스</a><button data-action="portal-logout" class="subtle">로그아웃</button></div></header><section class="portal-project-heading"><div><h1>${escapeHtml(portal.name)}</h1><p>${portal.owner ? "프로젝트 운영자" : "초대 고객"} · 프로젝트 전용 QA</p></div>${portal.owner ? '<button class="subtle" data-portal-stats>요청자별 통계</button>' : ""}<button class="primary" data-portal-submit>+ QA 접수하기</button></section>
        <div class="portal-statistics">${[["TOTAL", "전체 접수"], ...Object.entries(states)].map(([key, label]) => `<div><span>${label}</span><strong>${list.counts[key]}</strong></div>`).join("")}</div>
        ${requester ? `<p>요청자: ${escapeHtml(requesterName)} <button class="text-button" data-requester-clear>전체 요청자 보기</button></p>` : ""}<form id="customer-qa-filter" class="customer-qa-filter"><label>제목 또는 접수번호 검색<input name="search" maxlength="200" value="${escapeHtml(search)}"></label><label>상태<select name="status"><option value="">전체 상태</option>${options(states, filter)}</select></label><button type="submit" class="subtle">검색</button></form>
        <div class="portal-table-wrap"><table class="portal-qa-table" aria-label="프로젝트 QA 목록"><thead><tr><th scope="col">접수번호</th><th scope="col">제목</th>${portal.owner ? '<th scope="col">요청자</th>' : ""}<th scope="col">상태</th><th scope="col">접수일</th><th scope="col">업데이트</th></tr></thead><tbody>${list.items.map((q) => `<tr><td>${escapeHtml(q.number)}</td><td><button class="text-button" data-portal-qa="${q.id}">${escapeHtml(q.title)}</button></td>${portal.owner ? `<td>${escapeHtml(q.requester.name)}<br><small>${escapeHtml(q.requester.email)}</small></td>` : ""}<td>${escapeHtml(states[q.status])}</td><td>${date(q.createdAt)}</td><td>${date(q.updatedAt)}</td></tr>`).join("") || `<tr><td colspan="${portal.owner ? 6 : 5}">접수된 QA가 없습니다.</td></tr>`}</tbody></table></div>
        <div class="portal-paging">${before ? '<button class="subtle" data-portal-first>처음 목록</button>' : ""}${list.next ? `<button class="subtle" data-portal-next="${list.next}">다음 목록</button>` : ""}</div></main>`;
    } catch (error) {
      if (!permitted(ticket, owner)) return;
      current = null;
      let pending;
      if (error.status === 404) {
        const invites = await request(api);
        if (!permitted(ticket, owner)) return;
        pending = invites.find((p) => p.id === id && p.state === "PENDING");
      }
      $("#app").innerHTML =
        `<main class="customer-portal"><h1>${pending ? escapeHtml(pending.name) + " QA 초대" : "고객 QA 포털에 접근할 수 없습니다."}</h1><p>${pending ? "이 프로젝트의 QA를 접수·조회하려면 초대를 수락하세요." : "참여 권한과 로그인 상태를 확인해 주세요."}</p>${pending ? `<button class="primary" data-portal-accept="${id}">초대 수락</button>` : ""}<a class="text-button" href="/">내 워크스페이스로</a></main>`;
    }
  }
  async function statistics(from = "", to = "") {
    const portal = current,
      owner = me?.id,
      ticket = generation;
    if (!portal?.owner) return;
    const report = await request(
      url(portal.id) + "/stats?" + new URLSearchParams({ from, to }),
    );
    if (!permitted(ticket, owner)) return;
    const head =
      '<tr><th scope="col">요청자</th><th scope="col">전체</th>' +
      Object.values(states)
        .map((s) => '<th scope="col">' + s + "</th>")
        .join("") +
      '<th scope="col">목록</th></tr>';
    modal(
      "요청자별 QA 통계 · " + escapeHtml(portal.name),
      "<p>접수일 기준 · 대한민국 시간(Asia/Seoul) · 최대 366일. 상태는 현재 처리 상태입니다.</p>" +
        field("시작일", "from", report.from, "date") +
        field("종료일", "to", report.to, "date") +
        "<p>총 접수 " +
        report.total +
        "건 · 요청자 " +
        report.requesters.length +
        "명</p>" +
        '<div class="portal-table-wrap"><table class="portal-qa-table" aria-label="요청자별 QA 통계"><thead>' +
        head +
        "</thead><tbody>" +
        (report.requesters
          .map(
            (r) =>
              "<tr><td>" +
              escapeHtml(r.name) +
              "<br>" +
              escapeHtml(r.email) +
              "</td><td>" +
              r.total +
              "</td>" +
              Object.keys(states)
                .map((s) => "<td>" + r.byStatus[s] + "</td>")
                .join("") +
              '<td><button type="button" class="text-button" data-requester-list="' +
              r.id +
              '" data-requester-name="' +
              escapeHtml(r.name + " (" + r.email + ")") +
              '">요청 보기</button></td></tr>',
          )
          .join("") || '<tr><td colspan="7">접수된 QA가 없습니다.</td></tr>') +
        "</tbody></table></div><p>유형별: 오류 " +
        report.byKind.BUG +
        " · 개선 " +
        report.byKind.IMPROVEMENT +
        " · 기타 " +
        report.byKind.OTHER +
        "</p>" +
        "<details><summary>일별 접수 현황</summary>" +
        Object.entries(report.days)
          .map(([day, count]) => "<p>" + day + " · " + count + "건</p>")
          .join("") +
        "</details>",
      async (form) => {
        await statistics(form.get("from"), form.get("to"));
      },
      "기간 적용",
    );
  }
  window.DIMCustomerPortalRender = () =>
    render().catch((e) => toast(e.message));
  document.addEventListener("click", (event) => {
    const target = event.target.closest(
      "[data-portal-manage],[data-portal-revoke],[data-portal-accept],[data-portal-qa],[data-portal-submit],[data-portal-next],[data-portal-first],[data-portal-stats],[data-requester-list],[data-requester-clear]",
    );
    if (!target) return;
    event.preventDefault();
    (async () => {
      if (target.hasAttribute("data-portal-stats")) return statistics();
      if (
        target.dataset.requesterList ||
        target.hasAttribute("data-requester-clear")
      ) {
        requester = target.dataset.requesterList || "";
        requesterName = target.dataset.requesterName || "";
        before = 0;
        $("#modal").close();
        return render();
      }
      if (target.dataset.portalManage)
        return manage(target.dataset.portalManage);
      if (target.dataset.portalRevoke) {
        await request(
          url(target.dataset.portal) +
            "/members/" +
            target.dataset.portalRevoke,
          { method: "DELETE" },
        );
        return manage(target.dataset.portal);
      }
      if (target.dataset.portalAccept) {
        await request(url(target.dataset.portalAccept) + "/accept", {
          method: "POST",
        });
        return portalId() ? render() : home();
      }
      if (target.dataset.portalQa) return detail(target.dataset.portalQa);
      if (target.hasAttribute("data-portal-submit")) return submit();
      before = target.hasAttribute("data-portal-first")
        ? 0
        : Number(target.dataset.portalNext);
      return render();
    })().catch((e) => toast(e.message));
  });
  document.addEventListener("submit", (event) => {
    if (event.target.id !== "customer-qa-filter") return;
    event.preventDefault();
    const form = new FormData(event.target);
    search = form.get("search");
    filter = form.get("status");
    before = 0;
    render().catch((e) => toast(e.message));
  });
  if (me && portalId()) window.DIMCustomerPortalRender();
})();
