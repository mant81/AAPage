"use strict";
const $ = (selector, root = document) => root.querySelector(selector);
const escapeHtml = (value) =>
  String(value ?? "").replace(
    /[&<>"']/g,
    (c) =>
      ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[
        c
      ],
  );
const uid = () => crypto.randomUUID();
const today = () =>
  new Date().toLocaleDateString("sv-SE", { timeZone: "Asia/Seoul" });
const paths = {
  code: "m8 6-6 6 6 6m8-12 6 6-6 6m-3-15-2 18",
  bug: "M8 8h8v9a4 4 0 0 1-8 0Zm1-1a3 3 0 0 1 6 0M12 9v11M5 4l3 3m8 0 3-3M3 10h5m8 0h5M3 16h5m8 0h5M4 22l4-4m8 0 4 4",
  chat: "M4 4h16v12H9l-5 4Zm4 5h.1m4 0h.1m4 0h.1",
  chart: "M3 3v18h18M7 16V9m5 7V5m5 11v-5",
  users:
    "M16 21v-3a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v3M13 3a4 4 0 1 1 0 8m4 3a4 4 0 0 1 5 4v3M10 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0",
  user: "M20 21v-3a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v3ZM16 6a4 4 0 1 1-8 0 4 4 0 0 1 8 0",
  help: "M9 8a3 3 0 0 1 6 0c0 2-3 2-3 5m0 4h.01M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0",
  layers: "m12 2 10 5-10 5L2 7Zm-10 10 10 5 10-5M2 17l10 5 10-5",
  spinner: "M21 12a9 9 0 1 1-5-8M21 4v5h-5",
  upload: "M12 17V3m-5 5 5-5 5 5M4 16v5h16v-5",
  home: "M3 10 12 3l9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1Z",
  pages: "M14 2H5v20h14V7Zm0 0v6h5M8 12h8M8 16h8",
  tasks: "M9 5H5v16h14V5h-4M9 3h6v4H9ZM8 12l2 2 5-5",
  calendar: "M4 5h16v16H4ZM8 2v6m8-6v6M4 10h16",
  vault: "M5 10h14v11H5Zm3 0V6a4 4 0 0 1 8 0v4m-4 5v3",
  bell: "M18 8a6 6 0 0 0-12 0v6l-2 3h16l-2-3Zm-8 12h4",
  settings:
    "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8ZM10 2h4l1 3 3 1 3 3-2 3 1 3-3 3-3-1-2 3-3-2-3-1-1-4-3-2 2-3 1-3 4-1Z",
  search: "m21 21-5-5M18 10a8 8 0 1 1-16 0 8 8 0 0 1 16 0",
  arrow: "M5 12h14m-5-5 5 5-5 5",
  plus: "M12 5v14M5 12h14",
  folder: "M3 5h7l2 3h9v12H3Z",
  chevron: "m9 5 7 7-7 7",
  check: "m5 12 4 4L19 6",
  more: "M5 12h.01M12 12h.01M19 12h.01",
  clock: "M12 7v5l3 2M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0",
  star: "m12 3 3 6 7 1-5 5 1 7-6-3-6 3 1-7-5-5 7-1Z",
  close: "m6 6 12 12M6 18 18 6",
  note: "M4 3h16v13l-5 5H4Zm11 18v-5h5M8 8h8m-8 4h6",
  logout: "M9 3H3v18h6m5-14 5 5-5 5m-7-5h15",
  download: "M12 3v12m-5-5 5 5 5-5M4 17v4h16v-4",
  menu: "M3 6h18M3 12h18M3 18h18",
  link: "m10 14 4-4m-6 6-1 1a4 4 0 0 1-6-6l5-5a4 4 0 0 1 6 0m0 12a4 4 0 0 0 6 0l5-5a4 4 0 0 0-6-6l-1 1",
};
const icon = (name, size = 20) =>
  '<svg width="' +
  size +
  '" height="' +
  size +
  '" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="' +
  (paths[name] || paths.pages) +
  '"/></svg>';
const iconButtonNames = {
  menu: "메뉴 열기",
  "new-page": "새 페이지",
  "page-options": "페이지 메뉴",
  "close-sticky": "포스트잇 닫기",
};
const button = (text, action, style = "", symbol = "") =>
  '<button type="button" class="' +
  style +
  '" data-action="' +
  action +
  '"' +
  (!text && iconButtonNames[action]
    ? ' aria-label="' + iconButtonNames[action] + '"'
    : "") +
  (action === "menu"
    ? ' aria-controls="primary-sidebar" aria-expanded="false"'
    : action === "page-drawer"
      ? ' aria-controls="page-tree-panel" aria-expanded="' +
        (innerWidth > 760) +
        '"'
      : action === "page-info"
        ? ' aria-controls="page-info-panel" aria-expanded="' + infoOpen + '"'
        : "") +
  ">" +
  (symbol ? icon(symbol, 16) : "") +
  text +
  "</button>";
const labels = {
  admin: "운영 관리",
  home: "대시보드",
  projects: "프로젝트",
  qa: "QA",
  reports: "보고서",
  customers: "고객사",
  portal: "공개 링크",
  pages: "문서 (페이지)",
  tasks: "업무",
  calendar: "일정",
  vault: "계정 보관함",
  notifications: "알림 센터",
  settings: "설정",
};
const statuses = ["예정", "진행 중", "보류", "완료"];
const colors = ["purple", "blue", "orange", "green"];
let authExpired = false;
let saveFailure = false;
let pendingAuthEmail = "";
let me = null,
  csrf = null,
  revision = 0,
  view = "home",
  selected = "p1",
  taskFilter = "전체",
  activeTab = "전체 현황",
  saving = false,
  dirty = false,
  conflict = false,
  saveTimer,
  vaultKey = null,
  vaultItems = [],
  calendarDate = new Date(),
  sticky = null;
function initialData(sample = false) {
  return {
    schemaVersion: 1,
    projects: sample ? sampleProjects() : [],
    qas: sample ? sampleQAs() : [],
    customers: sample
      ? [{ id: "customer-a", name: "A사", email: "contact@example.test" }]
      : [],
    spaces: [
      { id: "s1", name: "회사 업무", color: "purple" },
      { id: "s2", name: "개발 프로젝트", color: "blue" },
      { id: "s3", name: "개인", color: "orange" },
    ],
    pages: sample
      ? [
          {
            id: "p1",
            space: "s2",
            parent: null,
            title: "DIMPage 서비스 기획",
            body: "# DIMPage 서비스 기획\n\n지식과 업무가 자연스럽게 이어지는 나만의 워크스페이스를 만듭니다.\n\n## 이번 주 목표\n\n- 페이지 기반 정보 구조 정리\n- 통합 검색 및 업무 연결\n- 사용자의 피드백 반영\n\n## 제품의 방향\n\n모든 업무는 하나의 페이지에서 시작합니다. 문서를 작성하고, 할 일을 연결하고, 중요한 일정을 함께 관리하세요.",
            favorite: true,
            updated: today(),
            history: [],
          },
          {
            id: "p2",
            space: "s1",
            parent: null,
            title: "인프라 관리",
            body: "# 인프라 관리\n\n서비스 운영 환경과 정기 점검 기록을 관리합니다.",
            favorite: true,
            updated: today(),
            history: [],
          },
          {
            id: "p3",
            space: "s1",
            parent: "p2",
            title: "운영 서버 관리",
            body: "# 운영 서버 관리\n\n## 정기 점검\n\n- 서비스 응답 확인\n- 백업 성공 여부 확인\n- 리소스 사용량 모니터링",
            favorite: false,
            updated: today(),
            history: [],
          },
          {
            id: "p4",
            space: "s2",
            parent: null,
            title: "디자인 시스템",
            body: "# 디자인 시스템\n\n## 컬러\n\nPrimary · Violet\nNeutral · Slate\n\n## 원칙\n\n편안한 여백, 명확한 정보, 일관된 경험.",
            favorite: true,
            updated: today(),
            history: [],
          },
          {
            id: "p5",
            space: "s3",
            parent: null,
            title: "나의 성장 기록",
            body: "# 나의 성장 기록\n\n오늘 배운 것과 내일 시도할 것을 기록해 보세요.",
            favorite: false,
            updated: today(),
            history: [],
          },
        ]
      : [],
    tasks: sample ? sampleTasks() : [],
    events: [],
    notifications: sample
      ? [
          {
            id: uid(),
            title: "DIMPage에 오신 것을 환영합니다",
            text: "나의 지식과 업무를 한곳에서 연결해 보세요.",
            page: "p1",
            read: false,
            time: new Date().toISOString(),
          },
        ]
      : [],
    trash: [],
    vault: null,
  };
}
let collapsedPages = new Set();
let editor = null;
let data = initialData();
function toast(text) {
  $("#toast").textContent = text;
  $("#toast").classList.add("visible");
  setTimeout(() => $("#toast").classList.remove("visible"), 3500);
}
async function appFetch(url, options = {}) {
  try {
    return await fetch(url, options);
  } catch (cause) {
    if (options.signal?.aborted && cause.name === "AbortError") throw cause;
    throw new Error(
      cause.name === "TimeoutError"
        ? "응답이 지연되고 있습니다. 연결 상태를 확인하고 다시 시도하세요."
        : "연결을 확인하고 다시 시도하세요. 작성 내용은 현재 화면에 보존되어 있습니다.",
      { cause },
    );
  }
}
async function request(url, options = {}) {
  if (!csrf)
    csrf = await (
      await appFetch("/api/csrf", { signal: AbortSignal.timeout(15000) })
    ).json();
  const response = await appFetch(url, {
    ...options,
    signal: options.signal || AbortSignal.timeout(15000),
    headers: {
      "Content-Type": "application/json",
      [csrf.headerName]: csrf.token,
      ...options.headers,
    },
  });
  if (!response.ok) {
    const errorBody = await response.json().catch(() => ({}));
    const error = new Error(
      errorBody.message ||
        (response.status === 409
          ? "다른 탭에서 변경되었습니다. 내 변경 내용을 내보낸 뒤 다시 불러오세요."
          : response.status === 401
            ? url === "/api/login"
              ? "이메일 인증 여부와 로그인 정보를 확인하세요."
              : "로그인이 필요합니다."
            : "요청을 처리하지 못했습니다. 입력값과 연결 상태를 확인하세요."),
    );
    error.status = response.status;
    throw error;
  }
  const responseText = await response.text();
  return responseText ? JSON.parse(responseText) : null;
}
const pageFields = [
  "title",
  "body",
  "content",
  "favorite",
  "tags",
  "vaultRefs",
];
let pageBases = new Map(),
  metadataBase = "",
  openTabs = [],
  infoOpen = false;
let treeWidth = 240;
const treeWindows = new Map();
function rememberNavigation() {
  if (!me) return;
  try {
    localStorage.setItem(
      "dimpage-navigation-" + me.id,
      JSON.stringify({
        openTabs,
        selected,
        treeWidth,
        collapsed: [...collapsedPages],
      }),
    );
  } catch {}
}
let pageBusy = false;
function setPageBusy(value) {
  pageBusy = value;
  $("#app").inert = value;
  for (const input of document.querySelectorAll("#page-title,#page-tags"))
    input.disabled = value;
  editor?.setEditable(!value, false);
  window.DIMStickyBusy?.(value);
  document.querySelector(".document")?.setAttribute("aria-busy", String(value));
}
const pageDraft = (p) =>
  JSON.stringify(
    Object.fromEntries(
      pageFields.map((k) => [
        k,
        p[k] ??
          (["tags", "vaultRefs"].includes(k)
            ? []
            : k === "favorite"
              ? false
              : k === "content"
                ? null
                : ""),
      ]),
    ),
  );
const metadata = (state = data) =>
  Object.fromEntries(
    Object.entries(state).filter(
      ([k]) =>
        ![
          "pages",
          "spaces",
          "trash",
          "recentPages",
          "taskProtocol",
          "calendarProtocol",
          "notificationProtocol",
          ...(state.calendarProtocol === 2 ? ["events", "notifications"] : []),
          ...(state.taskProtocol === 2 ? ["tasks"] : []),
        ].includes(k),
    ),
  );
function rememberServer() {
  window.DIMCustomerPortalReset?.();
  window.DIMCalendarReset?.();
  pageBases = new Map(
    data.pages.map((p) => [
      p.id,
      { revision: p.revision, draft: pageDraft(p) },
    ]),
  );
  metadataBase = JSON.stringify(metadata());
}
async function refreshWorkspace() {
  const result = await request("/api/workspace");
  if (
    vaultKey &&
    JSON.stringify(data.vault) !== JSON.stringify(result.data.vault)
  )
    lockVault();
  data = { ...initialData(false), ...result.data };
  revision = result.revision;
  rememberServer();
  dirty = false;
  saveFailure = false;
  conflict = false;
  openTabs = openTabs.filter((id) => data.pages.some((p) => p.id === id));
  if (!data.pages.some((p) => p.id === selected)) {
    selected = data.pages[0]?.id;
    if (view === "pages")
      history.replaceState(
        null,
        "",
        selected ? "/?page=" + encodeURIComponent(selected) : "/",
      );
  }
}
async function pageOperation(path, method, body) {
  if (pageBusy) throw new Error("이전 변경을 처리하고 있습니다.");
  setPageBusy(true);
  try {
    await flushChanges();
    const id = path.match(/^\/api\/pages\/([^/]+)/)?.[1];
    if (id && body.revision)
      body = {
        ...body,
        revision:
          data.pages.find((p) => p.id === id)?.revision || body.revision,
      };
    const result = await request(path, { method, body: JSON.stringify(body) });
    await refreshWorkspace();
    return result;
  } finally {
    setPageBusy(false);
  }
}
function pageInfo() {
  const p = data.pages.find((p) => p.id === selected);
  if (!p) return "";
  const headings = [];
  let index = 0;
  const stack = [...(p.content?.content || [])].reverse();
  while (stack.length) {
    const n = stack.pop();
    if (n.type === "heading")
      headings.push({
        index: index++,
        text: (n.content || []).map((c) => c.text || "").join(""),
      });
    if (n.content) stack.push(...[...n.content].reverse());
  }
  return `<aside id="page-info-panel" class="page-info" ${infoOpen ? "" : "hidden"}><h3>페이지 정보</h3><p>서버 버전 ${p.revision || "체험"}</p><p>${escapeHtml(p.updated)}</p><label class="field">태그 (쉼표로 구분)<input id="page-tags" value="${escapeHtml((p.tags || []).join(", "))}" maxlength="1000"></label><h3>목차</h3>${headings.map((h) => `<button data-heading="${h.index}" class="toc-item">${escapeHtml(h.text)}</button>`).join("") || "<p class=quiet>제목 블록을 추가하세요.</p>"}<h3>연결 일정</h3>${
    data.events
      .filter((e) => e.page === p.id)
      .map(
        (e) =>
          `<button data-event="${e.id}" class="toc-item">${escapeHtml(e.title)}</button>`,
      )
      .join("") || "<p class=quiet>연결된 일정이 없습니다.</p>"
  }${window.DIMVaultReferences?.(p) || ""}</aside>`;
}
function internalLinkForm() {
  if (!editor) return;
  modal(
    "페이지 링크",
    '<label class="field">페이지 검색<input id="link-page-query" placeholder="제목으로 찾기"></label><label class="field">연결할 페이지<select name="page">' +
      data.pages
        .map((p) => `<option value="${p.id}">${escapeHtml(p.title)}</option>`)
        .join("") +
      "</select></label>",
    (form) => {
      const id = form.get("page"),
        p = data.pages.find((p) => p.id === id);
      if (!p) throw new Error("연결할 페이지를 선택하세요.");
      if (editor.state.selection.empty)
        editor
          .chain()
          .focus()
          .insertContent({
            type: "text",
            text: p.title,
            marks: [{ type: "link", attrs: { href: "/?page=" + id } }],
          })
          .run();
      else
        editor
          .chain()
          .focus()
          .setLink({ href: "/?page=" + id })
          .run();
    },
    "링크 삽입",
  );
  $("#link-page-query").oninput = (event) => {
    const q = event.target.value.toLowerCase();
    $("#modal [name=page]").innerHTML = data.pages
      .filter((p) => p.title.toLowerCase().includes(q))
      .map((p) => `<option value="${p.id}">${escapeHtml(p.title)}</option>`)
      .join("");
  };
}
window.DIMSlashMenu = () => {
  const commands = {
    "제목 1": () => editor.chain().focus().toggleHeading({ level: 1 }).run(),
    "제목 2": () => editor.chain().focus().toggleHeading({ level: 2 }).run(),
    "제목 3": () => editor.chain().focus().toggleHeading({ level: 3 }).run(),
    "글머리 목록": () => editor.chain().focus().toggleBulletList().run(),
    "번호 목록": () => editor.chain().focus().toggleOrderedList().run(),
    체크리스트: () => editor.chain().focus().toggleTaskList().run(),
    코드: () => editor.chain().focus().toggleCodeBlock().run(),
    표: () =>
      editor
        .chain()
        .focus()
        .insertTable({ rows: 3, cols: 3, withHeaderRow: true })
        .run(),
    인용: () => editor.chain().focus().toggleBlockquote().run(),
    구분선: () => editor.chain().focus().setHorizontalRule().run(),
    "페이지 링크": internalLinkForm,
  };
  modal(
    "블록 삽입",
    '<input id="slash-query" aria-label="블록 검색" placeholder="블록 이름 검색"><div id="slash-items"></div>',
    null,
  );
  let current = 0;
  const draw = () => {
    current = 0;
    const q = $("#slash-query").value;
    $("#slash-items").innerHTML = Object.keys(commands)
      .filter((k) => k.includes(q))
      .map((k) => `<button type="button" class="slash-item">${k}</button>`)
      .join("");
    $("#slash-items")
      .querySelectorAll("button")
      .forEach(
        (b) =>
          (b.onclick = () => {
            $("#modal").close();
            commands[b.textContent]();
          }),
      );
    highlight();
  };
  const highlight = () =>
    $("#slash-items")
      .querySelectorAll("button")
      .forEach((b, i) => b.classList.toggle("active", i === current));
  $("#slash-query").oninput = draw;
  $("#slash-query").onkeydown = (e) => {
    const buttons = $("#slash-items").querySelectorAll("button");
    if (["ArrowDown", "ArrowUp", "Enter"].includes(e.key)) {
      e.preventDefault();
      if (e.key === "Enter") buttons[current]?.click();
      else {
        current =
          (current + (e.key === "ArrowDown" ? 1 : -1) + buttons.length) %
          buttons.length;
        highlight();
      }
    }
  };
  draw();
  $("#slash-query").focus();
};
function changed() {
  dirty = true;
  updateSaved("편집 중…");
  clearTimeout(saveTimer);
  saveTimer = setTimeout(save, 600);
}
let savePromise = null;
async function save() {
  if (savePromise) return savePromise;
  savePromise = savePendingChanges();
  try {
    return await savePromise;
  } finally {
    savePromise = null;
  }
}
async function flushChanges() {
  clearTimeout(saveTimer);
  if ((await save()) === false)
    throw new Error("변경 내용을 저장하지 못했습니다. 저장 상태를 확인하세요.");
  if (dirty && !conflict && !authExpired && (await save()) === false)
    throw new Error("변경 내용을 저장하지 못했습니다. 저장 상태를 확인하세요.");
  if (dirty || saving || conflict || authExpired)
    throw new Error("저장이 완료된 뒤 다시 시도하세요.");
}
async function savePageDraft(id, base, draft) {
  const owner = me?.id;
  try {
    return await request("/api/pages/" + id, {
      method: "PATCH",
      body: JSON.stringify({ ...JSON.parse(draft), revision: base.revision }),
    });
  } catch (error) {
    if (error.status !== 409) throw error;
    const current = await request("/api/pages/" + id);
    if (
      me?.id !== owner ||
      pageDraft(current) !== draft ||
      current.revision <= base.revision
    )
      throw error;
    // A previous response may have been lost. Acknowledge only the exact stored draft.
    const snapshot = await request("/api/workspace");
    const server = { ...initialData(false), ...snapshot.data };
    if (me?.id !== owner) throw error;
    if (JSON.stringify(metadata(server)) === metadataBase)
      current.taskState = {
        fromRevision: revision,
        revision: snapshot.revision,
        tasks: server.tasks,
      };
    return current;
  }
}
async function saveMetadataDraft(meta) {
  const owner = me?.id;
  try {
    return await request("/api/workspace", {
      method: "PUT",
      body: JSON.stringify({
        protocolVersion: 2,
        revision,
        data: JSON.parse(meta),
      }),
    });
  } catch (error) {
    if (error.status !== 409) throw error;
    const snapshot = await request("/api/workspace");
    const server = { ...initialData(false), ...snapshot.data };
    if (me?.id !== owner || JSON.stringify(metadata(server)) !== meta)
      throw error;
    return { revision: snapshot.revision };
  }
}
async function savePendingChanges() {
  if (!dirty || saving || conflict || authExpired) return;
  if (!me) {
    dirty = false;
    updateSaved("체험 중 · 메모리 저장");
    return;
  }
  saving = true;
  dirty = false;
  updateSaved("저장 중…");
  try {
    for (const page of data.pages) {
      const base = pageBases.get(page.id),
        draft = pageDraft(page);
      if (!base || base.draft === draft) continue;
      const result = await savePageDraft(page.id, base, draft);
      if (result.taskState) {
        const state = result.taskState;
        delete result.taskState;
        data.tasks = state.tasks;
        window.DIMCustomerPortalReset?.();
        window.DIMCalendarReset?.();
        if (view === "pages" && selected === page.id) {
          if ($("#checklist-links"))
            $("#checklist-links").innerHTML = checklistLinks(page);
          if ($(".linked-tasks"))
            $(".linked-tasks").innerHTML =
              "<h3>연결된 업무</h3>" +
              data.tasks
                .filter((t) => t.page === page.id)
                .map(taskRow)
                .join("") +
              button("업무 연결", "new-task", "text-button", "plus");
        }
        if (revision === state.fromRevision) revision = state.revision;
      }
      pageBases.set(page.id, {
        revision: result.revision,
        draft: pageDraft(result),
      });
      page.revision = result.revision;
      if (pageDraft(page) === draft) Object.assign(page, result);
    }
    const meta = JSON.stringify(metadata());
    if (meta !== metadataBase) {
      const result = await saveMetadataDraft(meta);
      revision = result.revision;
      metadataBase = meta;
    }
    saveFailure = false;
    updateSaved(dirty ? "편집 중…" : "모든 변경사항 저장됨");
    return true;
  } catch (error) {
    dirty = true;
    saveFailure = true;
    conflict = error.status === 409;
    updateSaved(
      conflict ? "변경 충돌 · 내보내기 필요" : "저장 실패 · 다시 시도",
    );
    toast(error.message);
    if (error.status === 401 || error.status === 403) {
      authExpired = true;
      me = null;
      csrf = null;
      lockVault();
      updateSaved("세션 만료 · 내보내기 필요");
      showExpiredSession();
    }
    if (conflict) showSaveConflict();
    return false;
  } finally {
    saving = false;
    if (dirty && !conflict && !authExpired) saveTimer = setTimeout(save, 5000);
  }
}
function updateSaved(text) {
  const el = $("#saved");
  if (el && el.textContent !== text) el.textContent = text;
  updateSaveRecovery();
}
function updateSaveRecovery() {
  const controls = $("#save-recovery");
  if (!controls) return;
  const visible = saveFailure || conflict || authExpired;
  const mode = authExpired ? "expired" : conflict ? "conflict" : "retry";
  controls.hidden = !visible;
  if (!visible) return;
  if (controls.dataset.mode !== mode) {
    controls.dataset.mode = mode;
    controls.innerHTML =
      (mode === "retry"
        ? button("저장 재시도", "retry-save", "text-button")
        : mode === "conflict"
          ? button("충돌 해결", "review-save-conflict", "text-button")
          : button("로그인 안내", "review-save-expiry", "text-button")) +
      button("복구용 사본 저장", "export-local-draft", "text-button");
  }
}
function showExpiredSession() {
  modal(
    "로그인 세션이 만료되었습니다",
    '<p class="quiet">작성 내용은 현재 화면에 보존되어 있습니다. 내보내기로 보관한 뒤 다시 로그인하세요.</p>' +
      button(
        "내 변경 내용 내보내기",
        "export-local-draft",
        "primary",
        "download",
      ) +
      button("다시 로그인", "login", "subtle"),
    null,
  );
}
function showSaveConflict() {
  modal(
    "다른 변경이 감지되었습니다",
    '<p class="quiet">작성 중인 내용은 현재 화면에 보존되어 있습니다. 먼저 내 변경 내용을 내보낸 다음 서버의 최신 내용을 불러오세요.</p>' +
      button(
        "내 변경 내용 내보내기",
        "export-local-draft",
        "primary",
        "download",
      ) +
      button("최신 내용 불러오기", "reload-workspace", "subtle"),
    null,
  );
}
function badge(status) {
  return (
    '<span class="badge ' +
    colors[statuses.indexOf(status)] +
    '"><i></i>' +
    escapeHtml(status) +
    "</span>"
  );
}
function pageName(id) {
  return data.pages.find((p) => p.id === id)?.title || "삭제된 페이지";
}
function sampleProjects() {
  return [
    {
      id: "project-a",
      name: "A사 고객 포털 구축",
      progress: 92,
      qa: 3,
      status: "QA 처리 중",
      page: "p1",
    },
    {
      id: "project-b",
      name: "B사 ERP 고도화",
      progress: 76,
      qa: 6,
      status: "개발 진행 중",
      page: "p2",
    },
    {
      id: "project-c",
      name: "C사 모바일 앱 개선",
      progress: 68,
      qa: 2,
      status: "개발 진행 중",
      page: "p3",
    },
    {
      id: "project-d",
      name: "D사 운영 사이트 리뉴얼",
      progress: 100,
      qa: 0,
      status: "완료 대기",
      page: "p4",
    },
    {
      id: "project-e",
      name: "사내 업무 시스템",
      progress: 71,
      qa: 1,
      status: "개발 진행 중",
      page: "p1",
    },
    {
      id: "project-f",
      name: "통합 관리 서비스",
      progress: 65,
      qa: 0,
      status: "개발 진행 중",
      page: "p2",
    },
    {
      id: "project-g",
      name: "신규 서비스 기획",
      progress: 74,
      qa: 0,
      status: "개발 진행 중",
      page: "p5",
    },
  ];
}
function sampleQAs() {
  const main = [
    {
      id: "qa-091",
      number: "QA-091",
      title: "모바일 화면 정렬 문제",
      status: "확인 요청",
      received: "11/29",
      updated: "12/02",
      page: "p1",
    },
    {
      id: "qa-087",
      number: "QA-087",
      title: "검색 결과 오류",
      status: "처리 중",
      received: "11/28",
      updated: "12/01",
      page: "p1",
    },
    {
      id: "qa-083",
      number: "QA-083",
      title: "로그인 시 간헐적 오류",
      status: "처리 중",
      received: "11/26",
      updated: "11/30",
      page: "p1",
    },
    {
      id: "qa-081",
      number: "QA-081",
      title: "회원가입 이메일 발송 실패",
      status: "완료",
      received: "11/24",
      updated: "11/27",
      page: "p1",
    },
  ];
  return main.concat(
    Array.from({ length: 8 }, (_, i) => ({
      id: "qa-" + (80 - i),
      number: "QA-0" + (80 - i),
      title: [
        "메뉴 이동 개선",
        "문서 표시 확인",
        "접근 권한 확인",
        "대시보드 개선",
        "일정 표시 개선",
        "페이지 저장 확인",
        "업무 상태 표시",
        "알림 표시 개선",
      ][i],
      status: i < 2 ? "처리 중" : i === 2 ? "확인 요청" : "완료",
      received: "11/23",
      updated: "11/27",
      page: "p1",
    })),
  );
}
function sampleTasks() {
  const personal = [
    {
      id: "dev-142",
      code: "DEV-142",
      title: "검색 기능 고도화",
      page: "p1",
      kind: "개발",
      status: "진행 중",
      due: "2026-12-06",
      mine: true,
    },
    {
      id: "dev-145",
      code: "DEV-145",
      title: "사용자 권한 정책 수정",
      page: "p2",
      kind: "개발",
      status: "진행 중",
      due: "2026-12-06",
      mine: true,
    },
    {
      id: "qa-task-087",
      code: "QA-087",
      title: "검색 결과 오류 (고객)",
      page: "p1",
      kind: "QA",
      status: "진행 중",
      displayStatus: "수정 중",
      due: "2026-12-04",
      mine: true,
    },
    {
      id: "qa-task-091",
      code: "QA-091",
      title: "모바일 화면 정렬 문제",
      page: "p1",
      kind: "QA",
      status: "진행 중",
      displayStatus: "검증 대기",
      due: "2026-12-05",
      mine: true,
    },
  ];
  const components = [
    "로그인",
    "통합 검색",
    "페이지 편집",
    "업무 관리",
    "일정 관리",
    "사용자 설정",
    "알림",
    "데이터 내보내기",
  ];
  for (let i = 4; i < 128; i++) {
    personal.push({
      id: "task-" + i,
      code: "DEV-" + (150 + i),
      title:
        components[i % 8] +
        " " +
        ["설계 검토", "기능 구현", "동작 점검", "화면 개선"][
          Math.floor(i / 8) % 4
        ],
      page: "p" + ((i % 5) + 1),
      kind: i === 4 ? "QA" : "개발",
      status: i < 72 ? "진행 중" : i < 90 ? "예정" : "완료",
      due: i < 9 ? "2026-11-20" : "2026-12-07",
      mine: i < 8,
    });
  }
  return personal;
}
function uiBadge(text, tone) {
  const tones = {
    "QA 처리 중": "orange",
    "개발 진행 중": "blue",
    "완료 대기": "green",
    "진행 중": "gray",
    "수정 중": "orange",
    "검증 대기": "gray",
    "확인 요청": "blue",
    "처리 중": "orange",
    완료: "green",
    개발: "blue",
    QA: "purple",
  };
  return (
    '<span class="ui-badge ' +
    (tone || tones[text] || "purple") +
    '">' +
    escapeHtml(text) +
    "</span>"
  );
}
function shell() {
  if (!me) {
    editor?.destroy();
    editor = null;
    $("#app").innerHTML = `<main id="auth-entry" class="auth-entry">
      <section class="auth-entry-card" aria-labelledby="auth-entry-title">
        <a class="auth-entry-brand" href="/" aria-label="DIMPage 홈"><span class="brand-mark" aria-hidden="true"></span>DIMPage</a>
        <h1 id="auth-entry-title">나만의 워크스페이스</h1>
        <p>페이지와 업무를 시작하려면 로그인해 주세요.</p>
        <div class="auth-entry-actions">${button("로그인", "login", "primary")}${button("회원가입", "register", "subtle")}</div>
        <p class="auth-entry-links"><a href="/terms.html">이용약관</a> · <a href="/privacy.html">개인정보 안내</a></p>
      </section>
    </main>`;
    return;
  }
  if (/^\/portal\/[^/]+\/?$/.test(location.pathname)) {
    window.DIMCustomerPortalRender?.();
    return;
  }
  const internal = [
    ["home", "대시보드", "home"],
    ["projects", "프로젝트", "folder"],
    ["tasks", "업무 (Job Pool)", "tasks"],
    ["qa", "QA", "chat"],
    ["pages", "문서 (페이지)", "pages"],
    ["calendar", "일정", "calendar"],
    ["reports", "보고서", "chart"],
  ];
  const portal = [
    ["customers", "고객사", "users"],
    ["portal", "공개 링크", "link"],
    ["settings", "포털 설정", "settings"],
  ];
  const nav = (items) =>
    items
      .map(
        ([id, title, symbol]) =>
          '<button class="nav-item ' +
          (view === id ? "active" : "") +
          '" data-view="' +
          id +
          '">' +
          icon(symbol) +
          "<span>" +
          title +
          "</span>" +
          (id === "qa" && data.qas?.length
            ? '<b class="count">' +
              (data.projects || []).reduce(
                (count, project) => count + project.qa,
                0,
              ) +
              "</b>"
            : "") +
          "</button>",
      )
      .join("");
  $("#app").innerHTML = `<a class="skip-link" href="#content">본문으로 이동</a>
    <aside id="primary-sidebar" class="sidebar reference-sidebar" aria-label="주 메뉴">
      <a class="brand" href="/" aria-label="DIMPage 홈"><span class="brand-mark"></span>DIMPage</a>
      <div class="nav-label">내부 관리</div><nav>${nav(internal)}</nav>
      <div class="nav-label portal-nav-label">고객 포털 관리</div><nav>${nav(portal)}</nav>
      ${me?.operator ? '<div class="nav-label">서비스 운영</div><nav>' + nav([["admin", "운영 관리", "settings"]]) + "</nav>" : ""}
      <nav><button class="nav-item" data-action="customer-portals">${icon("chat")}<span>고객 QA 포털</span></button></nav>
      <div class="sidebar-bottom"><button class="profile" data-action="auth"><span class="avatar">${escapeHtml(me.name?.slice(0, 1) || "사용자")}</span><span><strong>${escapeHtml(me.name || "사용자")}</strong><small>${me ? "개인 워크스페이스" : "개발팀"}</small></span><span class="collapse-symbol">≪</span></button></div>
    </aside>
    <div class="main-shell ${view === "home" ? "reference-home-shell" : ""}">
      <header class="topbar"><div class="topbar-title">${button("", "menu", "icon-button mobile-menu", "menu")}<strong>${labels[view] || "고객 포털"}</strong></div>
      <div class="header-actions"><button class="global-search" data-action="search" aria-label="전체 검색 (프로젝트, 업무, QA, 문서) ⌘ K" aria-keyshortcuts="Control+K Meta+K">${icon("search", 19)}<span>전체 검색 (프로젝트, 업무, QA, 문서)</span><kbd aria-hidden="true">⌘ K</kbd></button><button class="icon-button notification-button" data-view="notifications" aria-label="알림">${icon("bell", 22)}${data.notifications.some((n) => !n.read) ? "<i></i>" : ""}</button><button class="icon-button" data-action="help" aria-label="도움말">${icon("help", 22)}</button></div></header>
      <main id="content" tabindex="-1" aria-label="${labels[view] || "고객 포털"}"></main>
      <footer><span class="save-dot"></span><span id="saved" role="status" aria-live="polite" aria-atomic="true">${authExpired ? "세션 만료 · 내보내기 필요" : conflict ? "변경 충돌 · 내보내기 필요" : saveFailure ? "저장 실패 · 다시 시도" : me ? (dirty || saving ? "저장 중…" : "모든 변경사항 저장됨") : "체험 중 · 로그인하면 서버에 저장됩니다"}</span><span id="save-recovery" hidden></span><span class="footer-right">${icon("vault", 12)} 개인 비공개 워크스페이스</span></footer>
    </div>
    ${view === "home" ? '<aside class="reference-portals">' + portalCards() + "</aside>" : ""}`;
  renderContent();
  updateSaveRecovery();
}
let dashboardTaskFilter = "전체";
function dashboard() {
  const projects = data.projects || [],
    qas = data.qas || [];
  const progress = projects.length
    ? Math.round(
        projects.reduce((sum, p) => sum + p.progress, 0) / projects.length,
      )
    : 0;
  const total = data.tasks.length,
    ongoing = data.tasks.filter((t) => t.status === "진행 중").length,
    pending = data.tasks.filter(
      (t) => t.status === "예정" || t.status === "보류",
    ).length,
    done = data.tasks.filter((t) => t.status === "완료").length;
  const pendingQa = projects.reduce((count, project) => count + project.qa, 0);
  const mine = data.tasks.filter((t) => t.mine ?? true);
  const myTasks = mine
    .filter(
      (t) =>
        dashboardTaskFilter === "전체" ||
        (t.kind || "개발") === dashboardTaskFilter,
    )
    .slice(0, 4);
  const chart =
    "conic-gradient(#713bf0 0% " +
    (total ? (ongoing / total) * 100 : 0) +
    "%,#d7d8e0 " +
    (total ? (ongoing / total) * 100 : 0) +
    "% " +
    (total ? ((ongoing + pending) / total) * 100 : 0) +
    "%,#35cb66 " +
    (total ? ((ongoing + pending) / total) * 100 : 0) +
    "% 100%)";
  const projectRows = (
    activeTab === "담당자별" ? projects.slice().reverse() : projects
  ).slice(0, 4);
  return `
    <div class="reference-tabs">${["전체 현황", "프로젝트별", "담당자별"].map((tab) => '<button class="' + (activeTab === tab ? "selected" : "") + '" data-tab="' + tab + '">' + tab + "</button>").join("")}</div>
    <section class="reference-stats">
      ${[
        ["folder", "진행 중 프로젝트", projects.length, "", "purple"],
        ["code", "개발 진행률", progress + "%", "▲ +6%", "blue"],
        ["bug", "미처리 QA", pendingQa, "▲ +3", "red"],
        [
          "clock",
          "지연 업무",
          data.tasks.filter((t) => t.status !== "완료" && t.due < today())
            .length,
          "▼ -2",
          "red",
        ],
      ]
        .map(
          ([symbol, title, value, change, tone], i) => `
      <button class="reference-stat" data-view="${i === 0 ? "projects" : i === 2 ? "qa" : "tasks"}"><span class="stat-icon ${tone}">${icon(symbol, 24)}</span><div><span class="reference-stat-label">${title}</span><div class="reference-stat-value">${value}<small class="${i === 2 ? "negative" : "positive"}">${me ? "" : change}</small></div></div></button>`,
        )
        .join("")}
    </section>
    <div class="reference-grid project-overview">
      <section class="card project-status"><div class="card-heading"><h2>프로젝트 현황</h2><button class="text-button" data-view="projects">전체 보기 ${icon("chevron", 13)}</button></div>
      <table class="reference-table"><thead><tr><th>프로젝트</th><th>개발 진행률</th><th>QA (미처리)</th><th>상태</th></tr></thead><tbody>
      ${projectRows.map((p) => `<tr data-project-row="${p.id}"><td><button data-project="${p.id}">${escapeHtml(p.name)}</button></td><td><div class="progress-cell"><span class="progress-track"><i style="width:${p.progress}%"></i></span><span>${p.progress}%</span></div></td><td><button data-view="qa" class="${!p.qa ? "purple-text" : ""}">${p.qa}건</button></td><td>${uiBadge(p.status)}</td></tr>`).join("")}
      ${projects.length ? "" : '<tr><td colspan="4"><button class="text-button" data-action="new-project">+ 프로젝트 만들기</button></td></tr>'}</tbody></table></section>
      <section class="card reference-task-chart"><div class="card-heading"><h2>업무 현황 (전체)</h2></div><div class="reference-chart-body"><div class="reference-donut" style="background:${total ? chart : "#eeeaf8"}"><span><strong>${total}</strong><small>전체 업무</small></span></div><div class="reference-legend">${[
        ["진행 중", ongoing, "purple"],
        ["대기", pending, "gray"],
        ["완료", done, "green"],
      ]
        .map(
          ([title, count, color]) =>
            '<div><i class="' +
            color +
            '"></i><span>' +
            title +
            "</span><strong>" +
            count +
            " (" +
            (total ? Math.round((count / total) * 100) : 0) +
            "%)</strong></div>",
        )
        .join("")}</div></div></section>
    </div>
    <div class="reference-grid personal-overview">
      <section class="card reference-my-tasks"><div class="card-heading"><h2>내 업무</h2><button class="text-button" data-view="calendar">내 일정 보기 ${icon("chevron", 13)}</button></div>
        <div class="reference-task-tabs">${["전체", "개발", "QA"].map((kind) => '<button data-dashboard-filter="' + kind + '" class="' + (dashboardTaskFilter === kind ? "selected" : "") + '">' + kind + " <span>" + mine.filter((t) => kind === "전체" || (t.kind || "개발") === kind).length + "</span></button>").join("")}</div>
        <div class="reference-personal-tasks">${myTasks.map((t) => `<div class="reference-task"><button class="task-checkbox ${t.status === "완료" ? "checked" : ""}" data-complete="${t.id}" aria-label="${escapeHtml(t.title)} 완료 전환">${t.status === "완료" ? icon("check", 12) : ""}</button><button class="reference-task-title" data-edit-task="${t.id}"><b>${escapeHtml(t.code || "TASK")}</b><span>${escapeHtml(t.title)}</span></button>${uiBadge(t.kind || "개발")}${uiBadge(t.displayStatus || t.status)}<time>${escapeHtml(t.due?.slice(5).replace("-", "/") || "")}</time></div>`).join("")}</div>
        ${myTasks.length ? "" : button("+ 새 업무 추가", "new-task", "text-button")}
      </section>
      <section class="card reference-activity"><div class="card-heading"><h2>최근 활동</h2><button class="text-button" data-view="notifications">전체 보기 ${icon("chevron", 13)}</button></div>
      ${(me
        ? data.notifications.slice(0, 4)
        : [
            {
              title: "QA-091 상태 변경: 수정 중 → 검증 대기",
              time: "10분 전",
              symbol: "bug",
              tone: "red",
              page: "p1",
            },
            {
              title: "DEV-145 업무 진행 중으로 변경",
              time: "32분 전",
              symbol: "check",
              tone: "green",
              page: "p2",
            },
            {
              title: "김지훈님이 QA-087에 담당자로 배정됨",
              time: "1시간 전",
              symbol: "user",
              tone: "blue",
              page: "p1",
            },
            {
              title: "프로젝트 ‘B사 ERP 고도화’ 페이지 수정",
              time: "2시간 전",
              symbol: "pages",
              tone: "blue",
              page: "p2",
            },
          ]
      )
        .map(
          (n) =>
            `<button class="reference-activity-row" data-page="${n.page || ""}"><span class="activity-square ${n.tone || "purple"}">${icon(n.symbol || "bell", 20)}</span><span>${escapeHtml(n.title)}</span><time>${escapeHtml(me ? new Date(n.time).toLocaleTimeString("ko-KR", { hour: "2-digit", minute: "2-digit" }) : n.time)}</time></button>`,
        )
        .join("")}</section>
    </div>
    <section class="card reference-workflow"><div class="card-heading"><h2>Workflow 추적</h2><div>${uiBadge("개발 완료", "green")}${uiBadge("연결 QA " + qas.filter((q) => q.page === "p1" && q.status !== "완료").slice(0, 2).length + "건", "purple")}<button class="workflow-detail" data-action="workflow">상세 보기 ${icon("chevron", 12)}</button></div></div>
      <div class="workflow-title"><span class="activity-square purple">${icon("folder", 19)}</span><b>DEV-130</b> 로그인 기능 개선</div>
      <div class="workflow-timeline">${[
        ["업무 전환", "11/20", "check"],
        ["개발 시작", "11/21", "check"],
        ["개발 완료", "11/28", "check"],
        ["QA 접수", "11/29", "bug"],
        ["수정 완료", "12/02", "check"],
        ["검증 대기", "진행 중", ""],
      ]
        .map(
          ([label, date, symbol], i) =>
            `<button class="workflow-step step-${i}" data-action="workflow"><span class="workflow-circle">${symbol ? icon(symbol, 19) : ""}</span><strong>${label}</strong><small class="${i === 5 ? "negative" : ""}">${date}</small></button>`,
        )
        .join("")}</div>
    </section>${
      me
        ? '<section class="card home-pages"><h2>내 워크스페이스</h2><div><h3>최근 페이지</h3>' +
          (data.recentPages || [])
            .slice(0, 5)
            .map((id) => data.pages.find((p) => p.id === id))
            .filter(Boolean)
            .map(
              (p) =>
                `<button data-page="${p.id}">${escapeHtml(p.title)}</button>`,
            )
            .join("") +
          "<h3>즐겨찾기</h3>" +
          data.pages
            .filter((p) => p.favorite)
            .slice(0, 5)
            .map(
              (p) =>
                `<button data-page="${p.id}">${escapeHtml(p.title)}</button>`,
            )
            .join("") +
          (data.pages.length
            ? ""
            : button("첫 페이지 만들기", "onboarding-page", "primary")) +
          "</div></section>"
        : ""
    }`;
}
function portalCards() {
  const qas = data.qas || [];
  return `
    <section class="portal-card portal-list-card"><div class="portal-header"><span class="portal-logo"><span class="brand-mark"></span><strong>DIMPage <small>고객 포털</small></strong></span><span class="portal-label">고객 포털 (조회)</span></div>
      <div class="portal-project-banner"><span class="project-banner-icon">${icon("folder", 30)}</span><div><h2>프로젝트 A</h2><p>고객사 전용 QA 포털</p></div>${button("QA 접수하기", "focus-qa", "primary", "plus")}</div>
      <div class="portal-tabs"><button class="selected" data-action="qa-list-tab">내 QA 목록</button><button data-action="project-guide">프로젝트 안내</button></div>
      <div class="portal-counts">${[
        ["layers", "전체 접수", qas.length, "purple"],
        [
          "spinner",
          "처리 중",
          qas.filter((q) => q.status === "처리 중").length,
          "blue",
        ],
        [
          "chat",
          "확인 요청",
          qas.filter((q) => q.status === "확인 요청").length,
          "orange",
        ],
        [
          "check",
          "완료",
          qas.filter((q) => q.status === "완료").length,
          "green",
        ],
      ]
        .map(
          ([symbol, label, count, tone]) =>
            `<button data-portal-status="${label}"><span class="portal-count-icon ${tone}">${icon(symbol, 22)}</span><span><small>${label}</small><strong>${count}</strong></span></button>`,
        )
        .join("")}</div>
      <div class="portal-search"><label>${icon("search", 17)}<input id="portal-search" placeholder="제목 또는 접수번호 검색" aria-label="QA 검색"></label><select id="portal-status" aria-label="QA 상태"><option>전체 상태</option><option>처리 중</option><option>확인 요청</option><option>완료</option></select></div>
      <div id="portal-qa-table">${qaTable(qas.slice(0, 4))}</div>
    </section>
    <section class="portal-card portal-form-card"><div class="portal-header"><span class="portal-logo"><span class="brand-mark"></span><strong>DIMPage <small>고객 포털</small></strong></span><span class="portal-label">고객 포털 (QA 접수)</span></div>
      <div class="qa-form-heading"><span class="qa-form-icon">${icon("bug", 30)}</span><div><h2>QA 접수</h2><p>프로젝트 A에서 발견한 오류나 개선 요청을 등록해주세요.</p></div></div>
      <form id="portal-qa-form">
        <div class="qa-form-row"><label>유형 <em>*</em></label><div class="qa-type-options"><label><input type="radio" name="type" value="오류 (버그)" checked> 오류 (버그)</label><label><input type="radio" name="type" value="개선 요청"> 개선 요청</label><label><input type="radio" name="type" value="기타"> 기타</label></div></div>
        <div class="qa-form-row"><label for="qa-title">제목 <em>*</em></label><input id="qa-title" name="title" required maxlength="200" value="${me ? "" : "검색 시 일부 결과가 표시되지 않습니다."}" placeholder="제목을 입력하세요"></div>
        <div class="qa-form-row details-row"><label for="qa-description">상세 내용 <em>*</em></label><textarea id="qa-description" name="description" required placeholder="발견한 문제를 자세히 알려주세요.">${me ? "" : "특정 키워드로 검색할 때 결과가 일부만 표시됩니다.\n예) ‘프로젝트’로 검색하면 5건만 보이고, 총 10건이 있어야 합니다."}</textarea></div>
        <div class="qa-form-row attachment-row"><label>첨부 파일</label><button type="button" class="qa-upload" data-action="qa-attachment">${icon("upload", 24)}<span>파일을 끌어다 놓거나 선택하세요.</span><small>(이미지, 문서, 최대 10MB)</small></button></div>
        <div class="qa-submit-row">${button("취소", "cancel-qa", "subtle")}<button type="submit" class="primary">접수하기</button></div>
      </form>
    </section>`;
}
function qaTable(qas) {
  return (
    '<table class="portal-qa-table" aria-label="QA 접수 목록"><thead><tr><th scope="col">접수번호</th><th scope="col">제목</th><th scope="col">상태</th><th scope="col">접수일</th><th scope="col">최종 업데이트</th><th scope="col" aria-label="상세"></th></tr></thead><tbody>' +
    (qas.length
      ? qas
          .map(
            (q) =>
              `<tr><td>${escapeHtml(q.number)}</td><td><button data-qa="${q.id}">${escapeHtml(q.title)}</button></td><td>${uiBadge(q.status)}</td><td>${escapeHtml(q.received)}</td><td>${escapeHtml(q.updated)}</td><td><button data-qa="${q.id}" aria-label="${escapeHtml(q.number)} 상세">${icon("chevron", 13)}</button></td></tr>`,
          )
          .join("")
      : '<tr><td colspan="6" class="quiet">접수된 QA가 없습니다.</td></tr>') +
    "</tbody></table>"
  );
}
function projectsView() {
  return (
    heading(
      "PROJECTS",
      "프로젝트",
      "프로젝트 진행 상황과 연결된 페이지를 관리합니다.",
      button("새 프로젝트", "new-project", "primary", "plus"),
    ) +
    '<section class="card projects-list">' +
    (data.projects || [])
      .map(
        (p) =>
          `<button class="project-list-item" data-project="${p.id}"><span class="stat-icon purple">${icon("folder", 25)}</span><span><strong>${escapeHtml(p.name)}</strong><small>${escapeHtml(pageName(p.page))}</small></span><span class="progress-track"><i style="width:${p.progress}%"></i></span><b>${p.progress}%</b>${uiBadge(p.status)}${icon("chevron", 18)}</button>`,
      )
      .join("") +
    "</section>"
  );
}
function qaView() {
  return (
    heading(
      "QUALITY ASSURANCE",
      "QA",
      "접수된 오류와 개선 요청을 확인하고 처리합니다.",
      button("QA 접수", "new-qa", "primary", "plus"),
    ) +
    '<section class="card internal-qa">' +
    qaTable(data.qas || []) +
    "</section>"
  );
}
function reportsView() {
  return (
    heading(
      "REPORTS",
      "보고서",
      "업무와 프로젝트의 현재 현황을 확인합니다.",
      button("데이터 내보내기", "export", "subtle", "download"),
    ) +
    '<section class="card">' +
    dashboard().split('<div class="reference-grid personal-overview">')[0] +
    "</section>"
  );
}
function customersView() {
  return (
    heading(
      "CUSTOMERS",
      "고객사",
      "프로젝트별 고객 정보를 관리합니다.",
      button("고객사 추가", "new-customer", "primary", "plus"),
    ) +
    '<section class="card customers-list">' +
    (data.customers || [])
      .map(
        (c) =>
          `<div class="settings-line"><span class="stat-icon purple">${icon("users")}</span><span><strong>${escapeHtml(c.name)}</strong><small>${escapeHtml(c.email)}</small></span></div>`,
      )
      .join("") +
    "</section>"
  );
}
function openQA(id) {
  const qa = (data.qas || []).find((q) => q.id === id);
  if (!qa) return;
  modal(
    escapeHtml(qa.number) + " · " + escapeHtml(qa.title),
    '<p class="quiet">' +
      escapeHtml(
        qa.description || "접수된 내용을 확인하고 상태를 변경하세요.",
      ) +
      '</p><label class="field">처리 상태<select name="status">' +
      ["처리 중", "확인 요청", "완료"]
        .map(
          (s) =>
            "<option " +
            (qa.status === s ? "selected" : "") +
            ">" +
            s +
            "</option>",
        )
        .join("") +
      "</select></label>",
    (form) => {
      const wasPending = qa.status !== "완료";
      qa.status = form.get("status");
      const project =
        (data.projects || []).find((p) => p.id === qa.project) ||
        data.projects?.[0];
      if (project)
        project.qa = Math.max(
          0,
          project.qa + Number(qa.status !== "완료") - Number(wasPending),
        );
      qa.updated = today().slice(5).replace("-", "/");
      changed();
      shell();
    },
  );
}

function heading(eyebrow, title, subtitle, actions = "") {
  return (
    '<div class="page-heading"><div><div class="eyebrow">' +
    eyebrow +
    "</div><h1>" +
    title +
    "</h1><p>" +
    subtitle +
    '</p></div><div class="heading-actions">' +
    actions +
    "</div></div>"
  );
}
function cardTitle(title, action, text = "전체 보기") {
  return (
    '<div class="card-heading"><h2>' +
    title +
    "</h2>" +
    button(text + " " + icon("chevron", 12), action, "text-button") +
    "</div>"
  );
}
function taskRow(t) {
  return (
    '<div class="task-row"><button class="task-checkbox ' +
    (t.status === "완료" ? "checked" : "") +
    '" data-complete="' +
    t.id +
    '" aria-label="' +
    escapeHtml(t.title) +
    ' 완료 전환">' +
    (t.status === "완료" ? icon("check", 12) : "") +
    '</button><button class="task-name" data-edit-task="' +
    t.id +
    '"><strong class="' +
    (t.status === "완료" ? "done" : "") +
    '">' +
    escapeHtml(t.title) +
    "</strong><small>" +
    escapeHtml(pageName(t.page)) +
    "</small></button>" +
    badge(t.status) +
    '<span class="task-due">' +
    (t.due === today()
      ? "<i></i> 오늘"
      : escapeHtml(t.due?.slice(5) || "기한 없음")) +
    "</span></div>"
  );
}
function empty(symbol, title, desc) {
  return (
    '<div class="empty">' +
    icon(symbol, 32) +
    "<h3>" +
    title +
    "</h3><p>" +
    desc +
    "</p></div>"
  );
}
function tasksView() {
  return (
    heading(
      "MY TASKS",
      "나의 업무",
      "페이지에서 시작한 할 일, 한곳에서 관리하세요.",
      button("새 업무", "new-task", "primary", "plus"),
    ) +
    '<div class="filter-bar"><div class="task-tabs">' +
    ["전체", ...statuses]
      .map(
        (t) =>
          '<button class="' +
          (taskFilter === t ? "selected" : "") +
          '" data-taskfilter="' +
          t +
          '">' +
          t +
          "</button>",
      )
      .join("") +
    "</div><span>" +
    data.tasks.length +
    '개의 업무</span></div><section class="card all-tasks">' +
    data.tasks
      .filter((t) => taskFilter === "전체" || t.status === taskFilter)
      .map(taskRow)
      .join("") +
    (data.tasks.length
      ? ""
      : empty(
          "tasks",
          "아직 업무가 없어요",
          "페이지에 연결된 첫 업무를 만들어 보세요.",
        )) +
    "</section>"
  );
}
function tree(parent, space) {
  const children = new Map();
  for (const p of data.pages.filter((p) => p.space === space)) {
    const key = p.parent || "";
    if (!children.has(key)) children.set(key, []);
    children.get(key).push(p);
  }
  for (const group of children.values())
    group.sort(
      (a, b) =>
        (a.position || 0) - (b.position || 0) || a.id.localeCompare(b.id),
    );
  const pending = (children.get(parent || "") || [])
      .map((p) => ({ p, depth: 0 }))
      .reverse(),
    seen = new Set();
  const rows = [];
  while (pending.length) {
    const { p, depth } = pending.pop();
    if (seen.has(p.id)) continue;
    seen.add(p.id);
    const has = children.has(p.id),
      folded = collapsedPages.has(p.id);
    rows.push({ p, depth, has, folded });
    if (!folded)
      pending.push(
        ...(children.get(p.id) || [])
          .map((c) => ({ p: c, depth: depth + 1 }))
          .reverse(),
      );
  }
  const size = 200,
    state = treeWindows.get(space) || { offset: 0, selected: null };
  const selectedIndex = rows.findIndex(({ p }) => p.id === selected);
  if (state.selected !== selected && selectedIndex >= 0)
    state.offset = Math.floor(selectedIndex / size) * size;
  state.selected = selected;
  state.offset = Math.min(
    state.offset,
    Math.floor(Math.max(0, rows.length - 1) / size) * size,
  );
  treeWindows.set(space, state);
  const windowRows = rows.slice(state.offset, state.offset + size),
    context = new Set();
  // Keep the ancestors of the first visible row so indentation retains context.
  const byId = new Map(rows.map((row) => [row.p.id, row]));
  let ancestor = windowRows[0]?.p.parent;
  while (ancestor && byId.has(ancestor) && !context.has(ancestor)) {
    context.add(ancestor);
    ancestor = byId.get(ancestor).p.parent;
  }
  const visible = [
    ...rows.filter((row) => context.has(row.p.id)),
    ...windowRows,
  ];
  let html = visible
    .map(
      ({ p, depth, has, folded }) =>
        `<div class="tree-line" style="padding-left:${Math.min(depth, 12) * 12}px"><button class="tree-toggle" data-fold="${p.id}" aria-label="하위 페이지 ${folded ? "펼치기" : "접기"}" aria-expanded="${!folded}">${has ? (folded ? "›" : "⌄") : ""}</button><button class="tree-page ${selected === p.id ? "selected" : ""}" data-page="${p.id}" draggable="true">${icon("pages", 15)}<span>${escapeHtml(p.title)}</span></button><button class="tree-quick-action" data-child-of="${p.id}" aria-label="하위 페이지 추가">+</button><button class="tree-quick-action" data-options-for="${p.id}" aria-label="페이지 관리">···</button></div>`,
    )
    .join("");
  if (rows.length > size)
    html += `<div class="tree-quick" aria-label="페이지 목록 구간"><span>${state.offset + 1}–${Math.min(state.offset + size, rows.length)} / ${rows.length}</span><button data-tree-prev="${space}" ${state.offset === 0 ? "disabled" : ""}>이전 목록</button><button data-tree-next="${space}" ${state.offset + size >= rows.length ? "disabled" : ""}>다음 목록</button></div>`;
  return html;
}
function checklistItems(content) {
  const pending = [...(content?.content || [])].reverse(),
    items = [];
  while (pending.length) {
    const node = pending.pop();
    if (node.type === "taskItem" && node.attrs?.itemId) {
      const text = (n) => (n.text || "") + (n.content || []).map(text).join("");
      items.push({
        id: node.attrs.itemId,
        title: text(node.content?.[0] || {}) || "체크리스트 업무",
      });
    }
    if (node.content) pending.push(...[...node.content].reverse());
  }
  return items;
}
function checklistLinks(page) {
  const items = checklistItems(page.content);
  if (!items.length) return "";
  return (
    '<h3>체크리스트 업무 연결</h3><p class="quiet">체크 항목을 삭제해도 등록한 업무는 독립 업무로 유지됩니다.</p>' +
    items
      .map((item) => {
        const task = data.tasks.find(
          (t) => t.page === page.id && t.sourceItem === item.id,
        );
        return `<div class="checklist-link-row"><span>${escapeHtml(item.title)}</span>${task ? `<button data-edit-task="${task.id}" class="subtle">업무 보기 · ${escapeHtml(task.status)}</button>` : `<button data-register-item="${item.id}" class="subtle">업무로 등록</button>`}</div>`;
      })
      .join("")
  );
}
async function taskOperation(path, method, body) {
  if (pageBusy) throw new Error("이전 변경을 처리하고 있습니다.");
  setPageBusy(true);
  try {
    await flushChanges();
    let result;
    try {
      result = await request(path, { method, body: JSON.stringify(body) });
    } catch (error) {
      if (method !== "POST" || error.status) throw error;
      result = await request(path, { method, body: JSON.stringify(body) });
    }
    await refreshWorkspace();
    return result;
  } finally {
    setPageBusy(false);
  }
}
function pagesView() {
  const p = data.pages.find((p) => p.id === selected);
  return (
    '<div class="page-workspace"><aside id="page-tree-panel" class="page-tree" aria-label="페이지 목록"><div class="tree-heading"><strong>내 페이지</strong>' +
    button("", "new-page", "icon-button", "plus") +
    "</div>" +
    button("스페이스 관리", "manage-spaces", "text-button") +
    '<div class="tree-quick"><strong>즐겨찾기</strong>' +
    data.pages
      .filter((p) => p.favorite)
      .map((p) => `<button data-page="${p.id}">${escapeHtml(p.title)}</button>`)
      .join("") +
    "<strong>최근 방문</strong>" +
    (data.recentPages || [])
      .slice(0, 5)
      .map((id) => data.pages.find((p) => p.id === id))
      .filter(Boolean)
      .map((p) => `<button data-page="${p.id}">${escapeHtml(p.title)}</button>`)
      .join("") +
    "</div>" +
    data.spaces
      .map(
        (s) =>
          '<div class="tree-space"><span class="space-dot ' +
          s.color +
          '"></span>' +
          escapeHtml(s.name) +
          "</div>" +
          tree(null, s.id),
      )
      .join("") +
    '<button class="trash-link" data-action="trash">휴지통 <span>' +
    data.trash.length +
    '</span></button></aside><div class="tree-resizer" role="separator" tabindex="0" aria-orientation="vertical" aria-label="페이지 목록 너비" aria-valuemin="180" aria-valuemax="420" aria-valuenow="' +
    treeWidth +
    '"></div><section class="document">' +
    '<div class="document-tabs">' +
    button("페이지 목록", "page-drawer", "subtle") +
    openTabs
      .filter((id) => data.pages.some((p) => p.id === id))
      .map(
        (id) =>
          `<span class="page-tab ${id === selected ? "active" : ""}"><button data-page="${id}">${escapeHtml(pageName(id))}</button><button data-close-tab="${id}" aria-label="탭 닫기">×</button></span>`,
      )
      .join("") +
    "</div>" +
    (p
      ? '<div class="document-toolbar"><span>' +
        escapeHtml(data.spaces.find((s) => s.id === p.space)?.name) +
        '</span><div><button class="icon-button ' +
        (p.favorite ? "is-favorite" : "") +
        '" data-action="favorite" aria-label="즐겨찾기">' +
        icon("star", 18) +
        "</button>" +
        button("하위 페이지", "child-page", "subtle", "plus") +
        button("이력", "history", "subtle", "clock") +
        button("정보", "page-info", "subtle") +
        button("", "page-options", "icon-button", "more") +
        '</div></div><div class="document-body"><span class="document-icon">' +
        icon("pages", 36) +
        '</span><input id="page-title" class="document-title" value="' +
        escapeHtml(p.title) +
        '" aria-label="페이지 제목"><div class="document-meta">수정일 ' +
        escapeHtml(p.updated) +
        "<span>·</span> 개인 비공개" +
        button("포스트잇으로 열기", "sticky", "text-button", "note") +
        '</div><div class="format-toolbar">' +
        [
          "H1",
          "H2",
          "H3",
          "번호",
          "페이지 링크",
          "B",
          "I",
          "목록",
          "체크",
          "코드",
          "표",
          "인용",
          "구분선",
          "링크",
        ]
          .map((s) => '<button data-format="' + s + '">' + s + "</button>")
          .join("") +
        '<span>블록 편집기</span></div><div id="page-body"></div><div id="checklist-links">' +
        checklistLinks(p) +
        '</div><div class="linked-tasks"><h3>연결된 업무 <span>' +
        data.tasks.filter((t) => t.page === p.id).length +
        "</span></h3>" +
        data.tasks
          .filter((t) => t.page === p.id)
          .map(taskRow)
          .join("") +
        button("업무 연결", "new-task", "text-button", "plus") +
        "</div></div>"
      : empty(
          "pages",
          "새로운 생각을 기록해 보세요",
          "스페이스에서 문서·업무·일정을 함께 관리하세요.",
        ) +
        (!data.settings?.onboarded
          ? '<div class="onboarding-actions">' +
            button("첫 페이지 만들기", "onboarding-page", "primary") +
            button("나중에 시작", "onboarding-skip", "subtle") +
            "</div>"
          : "")) +
    "</section>" +
    pageInfo() +
    "</div>"
  );
}
function calendarView() {
  const year = calendarDate.getFullYear(),
    month = calendarDate.getMonth(),
    start = new Date(year, month, 1).getDay(),
    days = new Date(year, month + 1, 0).getDate();
  return (
    heading(
      "CALENDAR",
      "나의 일정",
      "페이지와 연결된 일정과 업무 마감을 확인하세요.",
      button("새 일정", "new-event", "primary", "plus"),
    ) +
    '<section class="card calendar-card"><div class="calendar-toolbar"><h2>' +
    year +
    "년 " +
    (month + 1) +
    "월</h2><div>" +
    button("‹", "prev-month", "subtle") +
    button("오늘", "today-month", "subtle") +
    button("›", "next-month", "subtle") +
    '</div></div><div class="calendar-grid">' +
    ["일", "월", "화", "수", "목", "금", "토"]
      .map((d) => '<div class="weekday">' + d + "</div>")
      .join("") +
    Array.from({ length: Math.ceil((start + days) / 7) * 7 }, (_, i) => {
      const d = i - start + 1,
        date =
          year +
          "-" +
          String(month + 1).padStart(2, "0") +
          "-" +
          String(d).padStart(2, "0");
      return (
        '<div class="calendar-cell ' +
        (d < 1 || d > days ? "outside" : "") +
        '">' +
        (d >= 1 && d <= days
          ? '<button class="day-number ' +
            (date === today() ? "today" : "") +
            '" data-date="' +
            date +
            '">' +
            d +
            "</button>" +
            data.events
              .filter((e) => e.date === date)
              .map(
                (e) =>
                  '<button class="calendar-event" data-event="' +
                  e.id +
                  '">' +
                  escapeHtml(e.time) +
                  " " +
                  escapeHtml(e.title) +
                  "</button>",
              )
              .join("") +
            data.tasks
              .filter((t) => t.due === date)
              .map(
                (t) =>
                  '<button class="calendar-task" data-edit-task="' +
                  t.id +
                  '">' +
                  (t.status === "완료" ? "✓ " : "○ ") +
                  escapeHtml(t.title) +
                  "</button>",
              )
              .join("")
          : "") +
        "</div>"
      );
    }).join("") +
    '</div><div class="calendar-key"><i class="purple"></i> 일정 <i class="blue"></i> 업무 마감 <span>Asia/Seoul</span></div></section>'
  );
}
function notificationsView() {
  return (
    heading(
      "INBOX",
      "알림 센터",
      "중요한 소식과 놓치지 말아야 할 일을 확인하세요.",
      button("모두 읽음", "read-all", "subtle", "check"),
    ) +
    '<section class="card notification-list">' +
    (data.notifications.length
      ? data.notifications
          .map(
            (n) =>
              '<div class="notification ' +
              (n.read ? "" : "unread") +
              '"><span class="activity-icon purple">' +
              icon("bell") +
              '</span><button data-notification="' +
              n.id +
              '"><strong>' +
              escapeHtml(n.title) +
              "</strong><p>" +
              escapeHtml(n.text) +
              "</p><small>" +
              new Date(n.time).toLocaleString("ko-KR") +
              "</small></button>" +
              (!n.read ? '<span class="unread-dot"></span>' : "") +
              "</div>",
          )
          .join("")
      : empty(
          "bell",
          "새로운 알림이 없어요",
          "업무와 일정의 소식을 이곳에서 확인하세요.",
        )) +
    "</section>"
  );
}
function vaultView() {
  return (
    heading(
      "PRIVATE VAULT",
      "계정 보관함",
      "중요한 계정 정보는 별도의 잠금으로 안전하게 관리하세요.",
      vaultKey
        ? button("복구키 재발급", "renew-recovery", "subtle") +
            button("보관함 잠금", "lock-vault", "subtle", "vault")
        : "",
    ) +
    (vaultKey
      ? '<section class="card vault-open"><div class="card-heading"><h2>보관된 계정 <span>' +
        vaultItems.length +
        "</span></h2>" +
        button("계정 추가", "new-secret", "primary", "plus") +
        "</div>" +
        vaultItems
          .map(
            (v, i) =>
              '<div class="vault-item"><span class="stat-icon purple">' +
              icon("vault") +
              "</span><span><strong>" +
              escapeHtml(v.name) +
              "</strong><small>" +
              escapeHtml(v.username) +
              "</small></span>" +
              button("비밀값 복사", "copy-secret-" + i, "subtle") +
              button("삭제", "delete-secret-" + i, "text-button") +
              "</div>",
          )
          .join("") +
        (vaultItems.length
          ? ""
          : empty(
              "vault",
              "아직 보관된 계정이 없어요",
              "새 계정을 추가해 보세요.",
            )) +
        "</section>"
      : '<section class="card vault-locked"><div class="lock-illustration">' +
        icon("vault", 48) +
        '</div><span class="eyebrow">ONLY FOR YOU</span><h2>' +
        (data.vault ? "보관함이 잠겨 있어요" : "나만의 안전한 보관함") +
        "</h2><p>마스터 비밀번호로 중요한 정보를 보호하세요.<br>비밀값은 브라우저에서 암호화되어 저장됩니다.</p>" +
        button(
          data.vault ? "잠금 해제" : "마스터 비밀번호 설정",
          "unlock-vault",
          "primary",
          "vault",
        ) +
        (data.vault?.version === 2
          ? button("복구키로 복구", "recover-vault", "text-button")
          : "") +
        "<small>마스터 비밀번호와 복구키를 모두 분실하면 복구할 수 없습니다.</small></section>")
  );
}
function settingsView() {
  return (
    heading(
      "PREFERENCES",
      "내 설정",
      "나의 워크스페이스와 데이터를 관리하세요.",
    ) +
    '<section class="card settings-card"><h2>프로필</h2><div class="settings-line"><span><strong>' +
    escapeHtml(me?.name || "체험 사용자") +
    "</strong><small>" +
    escapeHtml(me?.email || "로그인하면 나만의 공간에 저장할 수 있습니다.") +
    "</small></span>" +
    button(me ? "로그아웃" : "로그인 / 회원가입", "auth", "subtle") +
    '</div><div class="auth-links"><button data-view="vault" type="button" class="subtle">계정 보관함</button><button data-view="notifications" type="button" class="subtle">알림 센터</button></div><h2>계정 보안</h2><div class="settings-line"><span><strong>비밀번호와 로그인 기기</strong><small>비밀번호 변경 · 전체 기기 로그아웃 · 최근 보안 활동</small></span><div class="auth-links">' +
    (me
      ? button("비밀번호 변경", "change-password", "subtle") +
        button("모두 로그아웃", "revoke-sessions", "subtle") +
        button("보안 활동", "security-events", "subtle")
      : button("로그인", "login", "subtle")) +
    '</div></div><h2>데이터 관리</h2><div class="settings-line"><span><strong>내 데이터 내보내기</strong><small>페이지, 업무, 일정과 암호화된 보관함을 JSON으로 저장합니다.</small></span>' +
    button("JSON 내보내기", "export", "subtle", "download") +
    '</div><div class="settings-line"><span><strong>페이지 가져오기</strong><small>Markdown 또는 TXT 문서를 새 페이지로 가져옵니다.</small></span><button type="button" class="subtle" data-action="choose-page-file" aria-label="Markdown 또는 TXT 파일 선택">파일 선택</button><input type="file" id="import-file" accept=".md,.txt" hidden></div><div class="settings-line"><span><strong>휴지통</strong><small>삭제된 페이지를 복원할 수 있습니다.</small></span>' +
    button("휴지통 열기", "trash", "subtle") +
    '</div><h2>개발 버전 안내</h2><p class="quiet">DIMPage 0.1 · 개인 워크스페이스<br>운영 관리와 백업 고도화는 후속 개발 항목입니다.</p></section>' +
    (window.DIMEnhancementsSettings?.() || "")
  );
}
function renderContent() {
  if (editor) {
    editor.destroy();
    editor = null;
  }
  const views = {
    admin: () =>
      window.DIMAdminView?.() ||
      empty("settings", "운영 관리자", "화면을 준비하고 있습니다."),
    home: dashboard,
    projects: projectsView,
    qa: qaView,
    reports: reportsView,
    customers: customersView,
    portal: portalCards,
    pages: pagesView,
    tasks: tasksView,
    calendar: calendarView,
    vault: vaultView,
    notifications: notificationsView,
    settings: settingsView,
  };
  $("#content").className =
    view === "pages"
      ? "editor-content"
      : view === "home"
        ? "reference-dashboard"
        : "";
  $("#content").innerHTML = views[view]();
  if (view === "pages" && $("#page-body")) {
    const page = data.pages.find((p) => p.id === selected);
    editor = window.createDIMEditor($("#page-body"), page, (content, body) => {
      recordHistory(page);
      page.content = content;
      page.body = body;
      page.updated = today();
      if ($("#checklist-links"))
        $("#checklist-links").innerHTML = checklistLinks(page);
      changed();
      updateSaved("편집 중…");
      if (infoOpen && $(".page-info")) $(".page-info").outerHTML = pageInfo();
      window.DIMStickySync?.(page);
    });
  }
  if (view === "pages") {
    const workspace = $(".page-workspace");
    workspace.style.setProperty("--tree-width", treeWidth + "px");
    const resizer = $(".tree-resizer");
    const width = (value) => {
      treeWidth = Math.max(180, Math.min(420, value));
      workspace.style.setProperty("--tree-width", treeWidth + "px");
      resizer?.setAttribute("aria-valuenow", String(treeWidth));
    };
    if (resizer) {
      resizer.onpointerdown = (e) => {
        resizer.setPointerCapture(e.pointerId);
        resizer.onpointermove = (e) =>
          width(e.clientX - workspace.getBoundingClientRect().left);
        resizer.onpointerup = () => {
          resizer.onpointermove = null;
          rememberNavigation();
        };
      };
      resizer.onkeydown = (e) => {
        if (["ArrowLeft", "ArrowRight"].includes(e.key)) {
          e.preventDefault();
          width(treeWidth + (e.key === "ArrowRight" ? 20 : -20));
          rememberNavigation();
        }
      };
    }
  }
  window.DIMCalendarOnRender?.();
  window.DIMAdminOnRender?.();
  if (sticky) renderSticky();
}
function navigate(next) {
  view = next;
  shell();
  $("#content")?.focus({ preventScroll: true });
}
function openPage(id) {
  if (!data.pages.some((p) => p.id === id)) {
    toast("페이지를 찾을 수 없습니다.");
    return;
  }
  selected = id;
  openTabs = [...new Set([...openTabs, id])];
  data.recentPages = [
    id,
    ...(data.recentPages || []).filter((x) => x !== id),
  ].slice(0, 20);
  rememberNavigation();
  history.replaceState(null, "", "/?page=" + encodeURIComponent(id));
  if (me)
    request("/api/pages/" + id)
      .then((result) => {
        const local = data.pages.find((p) => p.id === id),
          base = pageBases.get(id);
        if (local && base && pageDraft(local) === base.draft && !saving) {
          Object.assign(local, result);
          pageBases.set(id, {
            revision: result.revision,
            draft: pageDraft(result),
          });
          if (
            selected === id &&
            view === "pages" &&
            !$(".tiptap:focus") &&
            !$("#page-title:focus")
          )
            renderContent();
        }
      })
      .catch((e) => toast(e.message));
  navigate("pages");
}
let modalOpener = null;
function modal(title, body, onSubmit, submit = "저장") {
  const dialog = $("#modal");
  if (!dialog.open && !dialog.contains(document.activeElement)) {
    const element = document.activeElement;
    const key = [
      "data-action",
      "data-edit-task",
      "data-register-item",
      "data-event",
      "data-view",
      "data-options-for",
      "data-portal-submit",
      "data-portal-qa",
      "data-portal-manage",
      "data-portal-stats",
    ].find((key) => element?.hasAttribute(key));
    modalOpener = {
      element,
      selector: key
        ? `[${key}="${CSS.escape(element.getAttribute(key))}"]`
        : element?.id
          ? "#" + CSS.escape(element.id)
          : null,
    };
  }
  dialog.setAttribute("aria-labelledby", "modal-title");
  dialog.innerHTML =
    '<form id="modal-form"><div class="modal-heading"><h2 id="modal-title">' +
    title +
    '</h2><button type="button" class="icon-button" data-action="close-modal" aria-label="닫기">' +
    icon("close") +
    "</button></div>" +
    body +
    '<div id="modal-error" role="alert" aria-atomic="true" tabindex="-1"></div>' +
    (onSubmit
      ? '<div class="modal-footer"><button type="button" class="subtle" data-action="close-modal">취소</button><button type="submit" class="primary">' +
        submit +
        "</button></div>"
      : "") +
    "</form>";
  if (!dialog.open) dialog.showModal();
  const currentForm = $("#modal-form");
  queueMicrotask(() => {
    if (!dialog.open || !currentForm.isConnected) return;
    const target =
      currentForm.querySelector(
        "input:not([type=hidden]):not([disabled]):not([readonly]),select:not([disabled]),textarea:not([disabled]):not([readonly])",
      ) || currentForm.querySelector("input[readonly],button");
    target?.focus({ preventScroll: true });
  });
  const clearClosedForm = () => {
    if (dialog.open && currentForm.isConnected) return;
    for (const input of currentForm.querySelectorAll(
      "input[type=password],#vault-recovery-code",
    )) {
      input.value = "";
      input.defaultValue = "";
      input.removeAttribute("value");
    }
    dialog.removeEventListener("close", clearClosedForm);
  };
  dialog.addEventListener("close", clearClosedForm);
  $("#modal-form").onsubmit = async (event) => {
    event.preventDefault();
    if (!onSubmit) return;
    const submitButton = $("button[type=submit]", dialog);
    submitButton.disabled = true;
    try {
      await onSubmit(new FormData(event.target));
      if (currentForm.isConnected && dialog.open) dialog.close();
    } catch (error) {
      if (currentForm.isConnected && $("#modal-error")) {
        $("#modal-error").textContent = error.message;
        $("#modal-error").focus({ preventScroll: true });
      }
    } finally {
      submitButton.disabled = false;
    }
  };
}
$("#modal").addEventListener("keydown", (event) => {
  if (event.key !== "Tab" || !$("#modal").open) return;
  const candidates = [
    ...$("#modal").querySelectorAll(
      'button,input,select,textarea,a[href],[contenteditable=true],[tabindex]:not([tabindex="-1"])',
    ),
  ].filter(
    (el) =>
      !el.matches(":disabled,[type=hidden]") &&
      el.tabIndex >= 0 &&
      el.getClientRects().length,
  );
  const first = candidates[0],
    last = candidates.at(-1);
  if (
    (event.shiftKey && document.activeElement === first) ||
    (!event.shiftKey && document.activeElement === last)
  ) {
    event.preventDefault();
    (event.shiftKey ? last : first)?.focus();
  }
});
$("#modal").addEventListener("close", () => {
  if ($("#modal").open) return;
  const active = document.activeElement;
  if (active && active !== document.body && !$("#modal").contains(active))
    return;
  const element = modalOpener?.element;
  const target = element?.isConnected
    ? element
    : modalOpener?.selector
      ? document.querySelector(modalOpener.selector)
      : null;
  if (
    target &&
    target !== document.body &&
    !target.closest("[inert]") &&
    target.getClientRects().length
  )
    target.focus({ preventScroll: true });
  else
    $(
      !me
        ? '#auth-entry [data-action="login"]'
        : /^\/portal\//.test(location.pathname)
          ? "#customer-portal"
          : view === "pages"
            ? "#page-title"
            : "#content",
    )?.focus({
      preventScroll: true,
    });
});
function field(label, name, value = "", type = "text", required = true) {
  return (
    '<label class="field">' +
    label +
    '<input name="' +
    name +
    '" type="' +
    type +
    '" value="' +
    escapeHtml(value) +
    '" ' +
    (required ? "required" : "") +
    "></label>"
  );
}
function pageSelect(value) {
  return (
    '<label class="field">연결 페이지<select name="page" required><option value="">페이지 선택</option>' +
    data.pages
      .map(
        (p) =>
          '<option value="' +
          p.id +
          '" ' +
          (p.id === value ? "selected" : "") +
          ">" +
          escapeHtml(p.title) +
          "</option>",
      )
      .join("") +
    "</select></label>"
  );
}
function addNotification(title, text, page) {
  if (me && data.notificationProtocol === 2) {
    const owner = me.id;
    request("/api/notifications/activity", {
      method: "POST",
      body: JSON.stringify({ id: uid(), title, text, page }),
    })
      .then((note) => {
        if (me?.id === owner) data.notifications.unshift(note);
      })
      .catch((error) => toast("활동 알림 저장 실패: " + error.message));
    return;
  }
  data.notifications.unshift({
    id: uid(),
    title,
    text,
    page,
    read: false,
    time: new Date().toISOString(),
  });
}
async function newPage(parent = null, space = null, imported = {}) {
  const p = {
    id: uid(),
    space:
      space ||
      data.pages.find((p) => p.id === parent)?.space ||
      data.spaces[0]?.id,
    parent,
    title: "제목 없는 페이지",
    body: "",
    content: { type: "doc", content: [{ type: "paragraph" }] },
    favorite: false,
    updated: today(),
    history: [],
  };
  if (!p.space) return toast("먼저 스페이스를 만들어 주세요.");
  Object.assign(p, imported);
  if (Object.hasOwn(imported, "body")) {
    const parser = window.createDIMEditor(
      document.createElement("div"),
      { ...p, content: imported.content || null },
      () => {},
    );
    try {
      p.content = parser.getJSON();
      p.body = parser.getMarkdown();
    } finally {
      parser.destroy();
    }
  }
  if (pageBusy) return;
  setPageBusy(true);
  try {
    if (me) {
      await flushChanges();
      updateSaved("페이지 생성 중…");
      let created;
      try {
        created = await request("/api/pages", {
          method: "POST",
          body: JSON.stringify(p),
        });
      } catch (error) {
        if (error.status) throw error;
        created = await request("/api/pages", {
          method: "POST",
          body: JSON.stringify(p),
        });
      }
      Object.assign(p, created);
      pageBases.set(p.id, { revision: p.revision, draft: pageDraft(p) });
    }
    data.pages.push(p);
    selected = p.id;
    history.replaceState(null, "", "/?page=" + encodeURIComponent(p.id));
    openTabs = [...new Set([...openTabs, p.id])];
    rememberNavigation();
    if (!me) changed();
    navigate("pages");
    updateSaved(me ? "모든 변경사항 저장됨" : "체험 중 · 메모리 저장");
  } finally {
    setPageBusy(false);
  }
  $("#page-title").focus();
  $("#page-title").select();
}
function taskCheckRow(item) {
  return `<label class="task-check-edit" data-id="${item.id}"><input type="checkbox" aria-label="세부 항목 완료" ${item.checked ? "checked" : ""}><input type="text" aria-label="세부 항목 내용" value="${escapeHtml(item.text)}" maxlength="2000" placeholder="세부 항목"></label>`;
}
function taskChecklistForm(task) {
  return (
    '<div class="field"><span>업무 체크리스트 (빈 항목은 제거)</span><div id="task-check-items">' +
    (task?.checklist || []).map(taskCheckRow).join("") +
    '</div><button type="button" data-add-task-check>항목 추가</button></div>'
  );
}
function editTask(id) {
  const creationId = uid();
  if (!data.pages.length) return toast("먼저 페이지를 만들어 주세요.");
  const task = data.tasks.find((t) => t.id === id);
  modal(
    task ? "업무 수정" : "새 업무",
    field("업무 제목", "title", task?.title) +
      pageSelect(task?.page || (view === "pages" ? selected : "")) +
      '<div class="field-row"><label class="field">상태<select name="status">' +
      statuses
        .map(
          (s) =>
            "<option " +
            (task?.status === s ? "selected" : "") +
            ">" +
            s +
            "</option>",
        )
        .join("") +
      '</select></label><label class="field">우선순위<select name="priority">' +
      ["보통", "높음", "낮음"]
        .map(
          (s) =>
            "<option " +
            (task?.priority === s ? "selected" : "") +
            ">" +
            s +
            "</option>",
        )
        .join("") +
      "</select></label></div>" +
      field("마감일", "due", task ? task.due || "" : today(), "date", false) +
      '<label class="field">설명<textarea name="description" maxlength="10000">' +
      escapeHtml(task?.description || "") +
      "</textarea></label>" +
      taskChecklistForm(task) +
      (window.DIMReminderFields?.(task) || "") +
      (task?.completedAt
        ? '<p class="quiet">완료 시각 ' +
          escapeHtml(new Date(task.completedAt).toLocaleString("ko-KR")) +
          "</p>"
        : "") +
      (task
        ? button("업무 삭제", "delete-task-" + task.id, "danger-text")
        : ""),
    async (form) => {
      const value = { id: task?.id || creationId, ...Object.fromEntries(form) };
      value.checklist = [
        ...document.querySelectorAll("#modal .task-check-edit"),
      ]
        .map((row) => ({
          id: row.dataset.id,
          text: row.querySelector("input[type=text]").value.trim(),
          checked: row.querySelector("input[type=checkbox]").checked,
        }))
        .filter((i) => i.text);
      delete value.checklistText;
      if (Object.hasOwn(value, "remindMinutes"))
        value.remindMinutes = Number(value.remindMinutes);
      if (me) {
        const body = { ...value };
        delete body.id;
        if (task) body.revision = task.revision;
        else body.id = value.id;
        await taskOperation(
          task ? "/api/tasks/" + task.id : "/api/tasks",
          task ? "PATCH" : "POST",
          body,
        );
        shell();
        return;
      }
      if (task) Object.assign(task, value);
      else data.tasks.push(value);
      addNotification(
        task ? "업무가 수정되었습니다" : "새 업무가 등록되었습니다",
        value.title,
        value.page,
      );
      changed();
      shell();
    },
  );
  if (task?.sourceItem) {
    $("#modal [name=title]").readOnly = true;
    $("#modal [name=page]").disabled = true;
  }
  $("#modal [data-add-task-check]").onclick = () => {
    $("#task-check-items").insertAdjacentHTML(
      "beforeend",
      taskCheckRow({ id: uid(), text: "", checked: false }),
    );
  };
}
function eventForm(date = today(), id = null) {
  if (!data.pages.length) return toast("먼저 페이지를 만들어 주세요.");
  const event = data.events.find((e) => e.id === id);
  modal(
    event ? "일정 수정" : "새 일정",
    field("일정 제목", "title", event?.title) +
      pageSelect(event?.page || selected) +
      '<div class="field-row">' +
      field("날짜", "date", event?.date || date, "date") +
      field("시작 시간 (서울)", "time", event?.time || "09:00", "time") +
      "</div>" +
      (event ? button("일정 삭제", "delete-event-" + id, "danger-text") : ""),
    (form) => {
      const value = {
        id: id || uid(),
        ...Object.fromEntries(form),
        timezone: "Asia/Seoul",
      };
      if (event) Object.assign(event, value);
      else data.events.push(value);
      addNotification("일정이 등록되었습니다", value.title, value.page);
      changed();
      shell();
    },
  );
}
function authModal(register = false) {
  if (me) {
    modal(
      "로그아웃",
      "<p>저장된 데이터는 다음 로그인에도 유지됩니다.</p>",
      async () => {
        await flushChanges();
        await request("/api/logout", { method: "POST" });
        endLocalSession();
      },
      "로그아웃",
    );
    return;
  }
  modal(
    register ? "DIMPage 회원가입" : "DIMPage 로그인",
    '<p class="modal-description">나의 지식과 업무가 연결되는 개인 워크스페이스</p>' +
      (register ? field("이름", "name") : "") +
      field("이메일", "email", pendingAuthEmail, "email") +
      field("비밀번호 (12~128자)", "password", "", "password") +
      (register ? field("비밀번호 확인", "confirmation", "", "password") : "") +
      (register
        ? '<input type="hidden" name="legalVersion" value="2026-12-01"><label class="check-line"><span><input type="checkbox" name="termsAccepted" value="true" required> <a href="/terms.html" target="_blank" rel="noopener">서비스 이용약관</a>에 동의합니다. (필수)</span></label><label class="check-line"><span><input type="checkbox" name="privacyAccepted" value="true" required> <a href="/privacy.html" target="_blank" rel="noopener">개인정보 수집·이용 안내</a>에 동의합니다. (필수)</span></label>'
        : "") +
      '<p class="auth-switch">' +
      (register ? "이미 계정이 있나요?" : "처음 방문하셨나요?") +
      button(
        register ? "로그인" : "회원가입",
        register ? "login" : "register",
        "text-button",
      ) +
      "</p>" +
      (register
        ? '<p class="quiet">가입 후 이메일 인증을 완료하면 로그인할 수 있습니다.</p>'
        : '<div class="auth-links">' +
          button("비밀번호 찾기", "forgot-password", "text-button") +
          button("인증 메일 재발송", "resend-verification", "text-button") +
          "</div>"),
    async (form) => {
      pendingAuthEmail = form.get("email").trim();
      if (register) {
        if (form.get("password") !== form.get("confirmation"))
          throw new Error("비밀번호가 일치하지 않습니다.");
        await request("/api/register", {
          method: "POST",
          body: JSON.stringify(Object.fromEntries(form)),
        });
        setTimeout(verificationNotice, 0);
        return;
      }
      const loginResult = await request("/api/login", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({
          username: pendingAuthEmail,
          password: form.get("password"),
        }),
      });
      csrf = null;
      if (loginResult.mfaRequired) {
        setTimeout(() => window.DIMMemberMfaChallenge?.(), 0);
        return;
      }
      await loadAccount();
      vaultKey = null;
      vaultItems = [];
      if (new URLSearchParams(location.search).has("page")) view = "pages";
      shell();
      toast("나의 워크스페이스에 오신 것을 환영합니다.");
    },
    register ? "가입하고 이메일 인증" : "로그인",
  );
  $("#modal input[name=password]").minLength = 12;
  $("#modal input[name=password]").maxLength = 128;
  $("#modal input[name=password]").autocomplete = register
    ? "new-password"
    : "current-password";
  $("#modal input[name=email]").autocomplete = "email";
}
function endLocalSession() {
  treeWindows.clear();
  window.DIMCustomerPortalReset?.();
  window.DIMCalendarReset?.();
  window.DIMPrivateReset?.();
  window.DIMTransferReset?.();
  window.DIMAdminReset?.();
  window.DIMEnhancementsReset?.();
  window.DIMCollaborationReset?.();
  window.DIMAttachmentsReset?.();
  window.DIMMemberMfaReset?.();
  window.DIMPushReset?.();
  vaultGeneration++;
  me = null;
  csrf = null;
  vaultKey = null;
  vaultItems = [];
  sticky = null;
  $("#sticky")?.remove();
  data = initialData();
  revision = 0;
  dirty = false;
  saveFailure = false;
  conflict = false;
  authExpired = false;
  clearTimeout(saveTimer);
  shell();
}
async function verificationNotice(reset = false) {
  const config = await request("/api/auth/config");
  modal(
    reset ? "비밀번호 재설정 메일 안내" : "이메일을 확인해 주세요",
    '<p class="quiet">안내 메일이 발송되는 경우 링크를 열어 절차를 진행해 주세요. 이메일 인증 링크는 24시간, 비밀번호 재설정 링크는 30분 동안 한 번 사용할 수 있습니다.</p>' +
      (config.delivery === "file"
        ? '<p class="auth-dev-note">개발 모드에서는 메일이 서버의 data/mail-outbox 폴더에 저장됩니다. 실제 이메일 전송에는 SMTP 설정이 필요합니다.</p>'
        : "") +
      button("인증 메일 재발송", "resend-verification", "subtle") +
      button("로그인으로 돌아가기", "login", "primary"),
    null,
  );
}
function requestAuthLink(reset) {
  modal(
    reset ? "비밀번호 찾기" : "이메일 인증 재발송",
    field("이메일", "email", pendingAuthEmail, "email") +
      '<p class="quiet">' +
      (reset
        ? "재설정 링크는 30분 동안 한 번 사용할 수 있습니다. 비밀번호 재설정 후 모든 세션이 종료됩니다."
        : "이메일 인증을 완료해야 로그인할 수 있습니다.") +
      "</p>",
    async (form) => {
      pendingAuthEmail = form.get("email").trim();
      await request(reset ? "/api/auth/forgot-password" : "/api/auth/resend", {
        method: "POST",
        body: JSON.stringify({ email: pendingAuthEmail }),
      });
      toast("해당 이메일로 진행 가능한 경우 안내 메일이 발송됩니다.");
      setTimeout(() => verificationNotice(reset), 0);
    },
    "안내 메일 보내기",
  );
}
function authTokenForm(token, reset) {
  modal(
    reset ? "새 비밀번호 설정" : "이메일 인증",
    reset
      ? field("새 비밀번호 (12~128자)", "password", "", "password") +
          field("새 비밀번호 확인", "confirmation", "", "password")
      : '<p class="quiet">이메일 주소를 인증하고 DIMPage를 시작하세요.</p>',
    async (form) => {
      if (reset && form.get("password") !== form.get("confirmation"))
        throw new Error("비밀번호가 일치하지 않습니다.");
      await request(reset ? "/api/auth/reset-password" : "/api/auth/verify", {
        method: "POST",
        body: JSON.stringify({ token, password: form.get("password") }),
      });
      if (reset) endLocalSession();
      toast(
        reset
          ? "비밀번호를 변경했습니다. 새 비밀번호로 로그인하세요."
          : "이메일 인증을 완료했습니다. 로그인해 주세요.",
      );
      setTimeout(() => authModal(false), 0);
    },
    reset ? "비밀번호 변경" : "이메일 인증 완료",
  );
}
function passwordChangeForm() {
  modal(
    "비밀번호 변경",
    field("현재 비밀번호", "currentPassword", "", "password") +
      field("새 비밀번호 (12~128자)", "newPassword", "", "password") +
      field("새 비밀번호 확인", "confirmation", "", "password") +
      '<p class="quiet">변경 후 모든 기기에서 다시 로그인해야 합니다. 보관함 마스터 비밀번호는 별도로 유지됩니다.</p>',
    async (form) => {
      if (form.get("newPassword") !== form.get("confirmation"))
        throw new Error("비밀번호가 일치하지 않습니다.");
      await flushChanges();
      await request("/api/auth/change-password", {
        method: "POST",
        body: JSON.stringify(Object.fromEntries(form)),
      });
      endLocalSession();
      toast("비밀번호를 변경했습니다. 다시 로그인하세요.");
    },
    "비밀번호 변경",
  );
}

async function loadAccount() {
  treeWindows.clear();
  vaultGeneration++;
  vaultKey = null;
  vaultItems = [];
  const account = await request("/api/me");
  await request("/api/tasks");
  await request("/api/events");
  const result = await request("/api/workspace");
  me = account;
  revision = result.revision;
  data = { ...initialData(false), ...result.data };
  rememberServer();
  openTabs = (data.settings?.openTabs || []).filter((id) =>
    data.pages.some((p) => p.id === id),
  );
  dirty = false;
  saveFailure = false;
  conflict = false;
  authExpired = false;
  selected =
    new URLSearchParams(location.search).get("page") ||
    data.settings?.selectedPage ||
    data.pages[0]?.id;
  if (!data.pages.some((p) => p.id === selected)) selected = data.pages[0]?.id;
  try {
    const nav = JSON.parse(
      localStorage.getItem("dimpage-navigation-" + me.id) || "null",
    );
    if (nav) {
      openTabs = (nav.openTabs || []).filter((id) =>
        data.pages.some((p) => p.id === id),
      );
      selected =
        new URLSearchParams(location.search).get("page") ||
        nav.selected ||
        selected;
      treeWidth = Math.max(180, Math.min(420, Number(nav.treeWidth) || 240));
      collapsedPages = new Set(nav.collapsed || []);
    }
  } catch {}
  if (!data.pages.some((p) => p.id === selected)) selected = data.pages[0]?.id;
  if (selected) openTabs = [...new Set([...openTabs, selected])];
  sticky =
    data.stickyView?.restore === false ? null : data.stickyView?.page || null;
}
function download(filename, content, type = "application/json") {
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([content], { type }));
  a.download = filename;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 1000);
}
function searchModal() {
  modal(
    "통합 검색",
    '<label class="search-input">' +
      icon("search") +
      '<input id="search-query" placeholder="페이지, 태그, 업무, 일정 검색…" autocomplete="off"></label><div class="search-filters"><select id="search-space" aria-label="스페이스 필터"><option value="">모든 스페이스</option>' +
      data.spaces
        .map((s) => `<option value="${s.id}">${escapeHtml(s.name)}</option>`)
        .join("") +
      '</select><select id="search-type" aria-label="종류 필터"><option value="all">모든 종류</option><option value="pages">페이지</option><option value="tasks">업무</option><option value="events">일정</option></select><input id="search-tag" aria-label="태그 필터" placeholder="태그"><input id="search-date" type="date" aria-label="수정일 이후"></div><div id="search-results" aria-live="polite"><p class="quiet">페이지 제목과 본문, 태그·업무·일정을 검색합니다.</p></div>',
    null,
  );
  let sequence = 0,
    timer,
    offset = 0;
  const run = async (append = false) => {
    const ticket = ++sequence,
      q = $("#search-query")?.value.trim();
    if (!append) offset = 0;
    if (!q) {
      $("#search-results").innerHTML =
        "<p class=quiet>검색어를 입력하세요.</p>";
      return;
    }
    const space = $("#search-space").value,
      type = $("#search-type").value,
      tag = $("#search-tag").value.trim(),
      modifiedAfter = $("#search-date").value;
    try {
      await flushChanges();
      let result;
      if (me)
        result = await request(
          "/api/search?" +
            new URLSearchParams({ q, space, type, tag, modifiedAfter, offset }),
        );
      else {
        const items = [
          ...data.pages.map((p) => ({ ...p, page: p.id, type: "pages" })),
          ...data.tasks.map((t) => ({ ...t, type: "tasks" })),
          ...data.events.map((e) => ({ ...e, type: "events" })),
        ].filter(
          (x) =>
            (type === "all" || x.type === type) &&
            (x.title + " " + (x.body || ""))
              .toLowerCase()
              .includes(q.toLowerCase()) &&
            (!space ||
              data.pages.find((p) => p.id === x.page)?.space === space),
        );
        result = { items, total: items.length };
      }
      if (ticket !== sequence || !$("#search-results")) return;
      const html = result.items
        .map(
          (r) =>
            `<button class="search-result" data-page="${r.page}">${icon("pages", 18)}<span>${escapeHtml(r.title)}</span><small>${{ pages: "페이지", tasks: "업무", events: "일정" }[r.type]}</small></button>`,
        )
        .join("");
      $("#search-more")?.remove();
      if (append) $("#search-results").insertAdjacentHTML("beforeend", html);
      else
        $("#search-results").innerHTML =
          `<p class="quiet">${result.total}개 결과</p>` + html;
      offset += result.items.length;
      if (offset < result.total) {
        $("#search-results").insertAdjacentHTML(
          "beforeend",
          '<button type="button" id="search-more">더 보기</button>',
        );
        $("#search-more").onclick = () => run(true);
      }
    } catch (e) {
      if (ticket === sequence && $("#search-results"))
        $("#search-results").textContent = e.message;
    }
  };
  for (const el of $("#modal").querySelectorAll(
    ".search-filters input,.search-filters select,#search-query",
  ))
    el.oninput = () => {
      sequence++;
      clearTimeout(timer);
      timer = setTimeout(() => run(), 200);
    };
  $("#search-query").focus();
}
async function encryptVault(items = vaultItems) {
  const generation = vaultGeneration,
    key = vaultKey,
    owner = me?.id,
    source = data.vault,
    snapshot = structuredClone(items);
  if (!key || document.hidden) throw new Error("보관함 잠금을 해제하세요.");
  const sealed = await window.DIMVault.sealPayload(source, key, snapshot);
  if (
    generation !== vaultGeneration ||
    vaultKey !== key ||
    me?.id !== owner ||
    document.hidden ||
    data.vault !== source
  )
    throw new Error("보관함 상태가 변경되었습니다. 다시 시도하세요.");
  data.vault = sealed;
  vaultItems = snapshot;
  changed();
}
let vaultLastActivity = Date.now();
let vaultGeneration = 0;
function lockVault() {
  vaultGeneration++;
  window.DIMVaultClear?.();
  if (
    $("#vault-recovery-code") ||
    $("#modal input[name=master]") ||
    $("#modal input[name=recovery]")
  ) {
    for (const input of $("#modal").querySelectorAll("input")) {
      input.value = "";
      input.defaultValue = "";
      input.removeAttribute("value");
    }
    $("#modal").close();
  }
  vaultKey = null;
  vaultItems = [];
  if (view === "vault" || view === "pages") renderContent();
}
function acceptVault(result, generation, source) {
  if (
    document.hidden ||
    generation !== vaultGeneration ||
    data.vault !== source
  )
    throw new Error("보관함 잠금 상태가 변경되었습니다. 다시 시도하세요.");
  data.vault = result.vault;
  vaultKey = result.key;
  vaultItems = result.items;
  vaultLastActivity = Date.now();
  changed();
  renderContent();
  if (result.recoveryCode)
    setTimeout(() => {
      if (
        generation === vaultGeneration &&
        vaultKey === result.key &&
        !document.hidden
      )
        showRecoveryCode(result.recoveryCode);
    }, 0);
}
function showRecoveryCode(code) {
  modal(
    "보관함 복구키 보관",
    '<p class="quiet">이 복구키를 비밀번호와 다른 안전한 위치에 보관하세요. 창을 닫으면 다시 표시되지 않습니다. 마스터 비밀번호와 복구키를 모두 분실하면 복구할 수 없습니다.</p>' +
      '<label class="field">복구키<input id="vault-recovery-code" readonly value="' +
      escapeHtml(code) +
      '"></label>',
    () => {},
    "안전한 곳에 보관했습니다",
  );
}
function unlockVault() {
  modal(
    data.vault ? "보관함 잠금 해제" : "마스터 비밀번호 설정",
    field("마스터 비밀번호 (12~128자)", "master", "", "password") +
      '<p class="quiet">로그인 비밀번호와 다른 비밀번호를 사용하세요. 복구키는 최초 생성 또는 이전 형식 이행 시 한 번 표시합니다.</p>',
    async (form) => {
      const generation = ++vaultGeneration,
        source = data.vault;
      const password = form.get("master");
      const result = source
        ? await window.DIMVault.unlockVault(source, password)
        : await window.DIMVault.createVault(password);
      acceptVault(result, generation, source);
    },
    "잠금 해제",
  );
}
function recoverVaultForm() {
  modal(
    "복구키로 마스터 비밀번호 변경",
    field("복구키", "recovery", "", "password") +
      field("새 마스터 비밀번호 (12~128자)", "master", "", "password") +
      field("새 마스터 비밀번호 확인", "confirmation", "", "password"),
    async (form) => {
      if (form.get("master") !== form.get("confirmation"))
        throw new Error("비밀번호가 일치하지 않습니다.");
      const generation = ++vaultGeneration,
        source = data.vault;
      const result = await window.DIMVault.recoverVault(
        source,
        form.get("recovery"),
        form.get("master"),
      );
      acceptVault(result, generation, source);
      toast("새 마스터 비밀번호로 보관함을 복구했습니다.");
    },
    "복구",
  );
}
for (const event of ["pointerdown", "keydown"])
  document.addEventListener(
    event,
    () => {
      vaultLastActivity = Date.now();
    },
    { passive: true },
  );
setInterval(() => {
  if (vaultKey && Date.now() - vaultLastActivity >= 5 * 60 * 1000) {
    lockVault();
    toast("5분 동안 사용하지 않아 보관함을 잠갔습니다.");
  }
}, 15000);
function renderSticky() {
  window.DIMRenderSticky?.();
}
function recordHistory(p) {
  if (me) return;
  p.history ||= [];
  if (!p.history.length || Date.now() - p.history.at(-1).time > 30000)
    p.history.push({
      body: p.body,
      content: structuredClone(p.content || null),
      title: p.title,
      time: Date.now(),
    });
  p.history = p.history.slice(-30);
}
const actions = {
  "recover-vault": recoverVaultForm,
  "renew-recovery": () =>
    modal(
      "복구키 재발급",
      field("마스터 비밀번호", "master", "", "password") +
        '<p class="quiet">재발급 후 이전 복구키는 사용할 수 없습니다.</p>',
      async (form) => {
        const generation = ++vaultGeneration,
          source = data.vault;
        const result = await window.DIMVault.renewRecoveryKey(
          source,
          form.get("master"),
        );
        acceptVault(result, generation, source);
      },
      "새 복구키 발급",
    ),
  "forgot-password": () => requestAuthLink(true),
  "resend-verification": () => requestAuthLink(false),
  "change-password": passwordChangeForm,
  "revoke-sessions": () =>
    modal(
      "모든 기기 로그아웃",
      '<p class="quiet">현재 기기를 포함한 모든 로그인 세션을 종료합니다.</p>',
      async () => {
        await flushChanges();
        await request("/api/auth/revoke-sessions", { method: "POST" });
        endLocalSession();
      },
      "모두 로그아웃",
    ),
  "security-events": async () => {
    const events = await request("/api/auth/events");
    const names = {
      REGISTER: "회원가입",
      EMAIL_VERIFIED: "이메일 인증",
      LOGIN: "로그인",
      PASSWORD_RESET: "비밀번호 재설정",
      PASSWORD_CHANGED: "비밀번호 변경",
      LOGIN_NEW_DEVICE: "새 기기 로그인",
      SESSIONS_REVOKED: "전체 세션 종료",
    };
    modal(
      "보안 활동",
      events
        .map(
          (event) =>
            '<div class="history-row"><span>' +
            escapeHtml(names[event.action] || event.action) +
            "</span><small>" +
            escapeHtml(
              new Date(event.time).toLocaleString("ko-KR", {
                timeZone: "Asia/Seoul",
              }),
            ) +
            "</small></div>",
        )
        .join(""),
      null,
    );
  },
  help: () =>
    modal(
      "DIMPage 도움말",
      '<p class="quiet">왼쪽 메뉴에서 프로젝트·업무·문서를 관리할 수 있습니다. Ctrl+K로 통합 검색을 열고, 프로필에서 로그인하면 개인 데이터가 서버에 저장됩니다.</p>',
      null,
    ),
  workflow: () =>
    modal(
      "DEV-130 · 로그인 기능 개선",
      '<p class="quiet">개발 완료 → QA 접수 → 수정 완료 → 검증 대기</p>' +
        qaTable((data.qas || []).filter((q) => q.page === "p1").slice(0, 2)),
      null,
    ),
  "focus-qa": () => {
    if (!$("#qa-title")) navigate("portal");
    $("#qa-title")?.focus();
    $(".portal-form-card")?.scrollIntoView({
      behavior: "smooth",
      block: "nearest",
    });
  },
  "qa-list-tab": () => {
    $("#portal-search").value = "";
    $("#portal-status").value = "전체 상태";
    filterPortalQA();
  },
  "project-guide": () =>
    modal(
      "프로젝트 A 안내",
      '<p class="quiet">프로젝트에서 발견한 오류와 개선 요청을 접수하고 처리 상태를 확인할 수 있습니다.</p>' +
        button("프로젝트 문서 열기", "pages", "primary"),
      null,
    ),
  "cancel-qa": () => {
    $("#portal-qa-form")?.reset();
    toast("입력 내용을 초기화했습니다.");
  },
  "qa-attachment": () => toast("파일 첨부는 후속 버전에서 지원됩니다."),
  "new-qa": () => {
    navigate("portal");
    $("#qa-title")?.focus();
  },
  "new-project": () => {
    if (!data.pages.length)
      return toast("먼저 프로젝트에 연결할 페이지를 만들어 주세요.");
    modal(
      "새 프로젝트",
      field("프로젝트 이름", "name") +
        pageSelect(selected) +
        field("개발 진행률 (%)", "progress", "0", "number"),
      (form) => {
        const progress = Number(form.get("progress"));
        if (progress < 0 || progress > 100)
          throw new Error("진행률은 0~100 사이로 입력하세요.");
        data.projects ||= [];
        data.projects.push({
          id: uid(),
          name: form.get("name"),
          page: form.get("page"),
          progress,
          qa: 0,
          status: "개발 진행 중",
        });
        changed();
        shell();
      },
    );
  },
  "new-customer": () =>
    modal(
      "고객사 추가",
      field("고객사 이름", "name") + field("담당 이메일", "email", "", "email"),
      (form) => {
        data.customers ||= [];
        data.customers.push({ id: uid(), ...Object.fromEntries(form) });
        changed();
        shell();
      },
    ),
  "reload-workspace": async () => {
    await loadAccount();
    $("#modal").close();
    shell();
  },
  menu: () => {
    const open = $(".sidebar").classList.toggle("mobile-open");
    const button = $('[data-action="menu"]');
    button?.setAttribute("aria-expanded", String(open));
    button?.setAttribute("aria-label", open ? "메뉴 닫기" : "메뉴 열기");
    if (open) $(".sidebar .nav-item.active, .sidebar .nav-item")?.focus();
  },
  "close-modal": () => $("#modal").close(),
  "new-page": () => newPage(),
  "child-page": () => newPage(selected),
  tasks: () => navigate("tasks"),
  pages: () => navigate("pages"),
  notifications: () => navigate("notifications"),
  "new-task": () => editTask(),
  "new-event": () => eventForm(),
  space: () =>
    modal("새 스페이스", field("스페이스 이름", "name"), (form) => {
      data.spaces.push({
        id: uid(),
        name: form.get("name"),
        color: colors[data.spaces.length % 4],
      });
      changed();
      shell();
    }),
  favorite: () => {
    const p = data.pages.find((p) => p.id === selected);
    p.favorite = !p.favorite;
    changed();
    renderContent();
  },
  history: () => {
    const p = data.pages.find((p) => p.id === selected);
    modal(
      "변경 이력",
      '<p class="quiet">복원하면 현재 내용도 새 이력으로 보관됩니다.</p>' +
        p.history
          .slice()
          .reverse()
          .map(
            (h, i) =>
              '<div class="history-row"><span>' +
              new Date(h.time).toLocaleString("ko-KR") +
              "<small>" +
              escapeHtml(h.body.slice(0, 80)) +
              "</small></span>" +
              button(
                "복원",
                "restore-" + (p.history.length - i - 1),
                "subtle",
              ) +
              "</div>",
          )
          .join("") +
        (p.history.length ? "" : "<p>아직 이전 이력이 없습니다.</p>"),
      null,
    );
  },
  "page-options": () =>
    modal(
      "페이지 관리",
      button("Markdown 내보내기", "export-page", "subtle", "download") +
        button("페이지 복제", "duplicate", "subtle", "pages") +
        button("템플릿으로 저장", "save-template", "subtle") +
        button("템플릿 열기", "templates", "subtle") +
        button("선택 페이지 공유", "manage-shares", "subtle") +
        button("암호화 첨부", "attachments", "subtle") +
        "<p class=quiet>하위 페이지까지 복제합니다. 연결 업무·일정은 복제하지 않습니다.</p>" +
        button("페이지 이동", "move-page", "subtle", "folder") +
        button("휴지통으로 이동", "delete-page", "danger-text"),
      null,
    ),
  "export-page": () => {
    const p = data.pages.find((p) => p.id === selected);
    download(p.title + ".md", p.body, "text/markdown");
  },
  duplicate: () => {
    const p = data.pages.find((p) => p.id === selected);
    const copy = {
      ...structuredClone(p),
      id: uid(),
      title: p.title + " (복사)",
      history: [],
    };
    data.pages.push(copy);
    changed();
    $("#modal").close();
    openPage(copy.id);
  },
  "move-page": () => {
    const p = data.pages.find((p) => p.id === selected);
    const descendants = new Set([p.id]);
    let size;
    do {
      size = descendants.size;
      data.pages
        .filter((x) => descendants.has(x.parent))
        .forEach((x) => descendants.add(x.id));
    } while (descendants.size > size);
    modal(
      "페이지 이동",
      '<label class="field">상위 페이지<select name="parent"><option value="">스페이스 최상위</option>' +
        data.pages
          .filter((x) => x.space === p.space && !descendants.has(x.id))
          .map(
            (x) =>
              '<option value="' +
              x.id +
              '">' +
              escapeHtml(x.title) +
              "</option>",
          )
          .join("") +
        "</select></label>",
      (form) => {
        p.parent = form.get("parent") || null;
        changed();
        shell();
      },
    );
  },
  "delete-page": () => {
    modal(
      "페이지 삭제",
      "<p>이 페이지와 하위 페이지를 휴지통으로 이동합니다. 연결 업무와 일정도 숨겨지며 복원 시 함께 돌아옵니다.</p>",
      () => {
        const ids = new Set([selected]);
        let size;
        do {
          size = ids.size;
          data.pages
            .filter((p) => ids.has(p.parent))
            .forEach((p) => ids.add(p.id));
        } while (size !== ids.size);
        data.trash.push({
          id: uid(),
          pages: data.pages.filter((p) => ids.has(p.id)),
          tasks: data.tasks.filter((t) => ids.has(t.page)),
          events: data.events.filter((e) => ids.has(e.page)),
        });
        data.pages = data.pages.filter((p) => !ids.has(p.id));
        data.tasks = data.tasks.filter((t) => !ids.has(t.page));
        data.events = data.events.filter((e) => !ids.has(e.page));
        selected = data.pages[0]?.id;
        changed();
        shell();
      },
      "삭제",
    );
  },
  trash: () =>
    modal(
      "휴지통",
      '<p class="quiet">페이지와 연결된 업무·일정을 함께 복원합니다.</p>' +
        data.trash
          .map(
            (t) =>
              '<div class="history-row"><span>' +
              escapeHtml(t.title || t.pages[0]?.title) +
              "</span>" +
              button("복원", "untrash-" + t.id, "subtle") +
              "</div>",
          )
          .join("") +
        (data.trash.length ? "" : "<p>휴지통이 비어 있습니다.</p>"),
      null,
    ),
  search: searchModal,
  auth: () => authModal(),
  register: () => authModal(true),
  login: () => authModal(),
  "read-all": () => {
    data.notifications.forEach((n) => (n.read = true));
    changed();
    shell();
  },
  export: () => {
    download("DIMPage-" + today() + ".json", JSON.stringify(data, null, 2));
    toast("내 데이터를 내보냈습니다.");
  },
  "prev-month": () => {
    calendarDate.setMonth(calendarDate.getMonth() - 1, 1);
    renderContent();
  },
  "next-month": () => {
    calendarDate.setMonth(calendarDate.getMonth() + 1, 1);
    renderContent();
  },
  "today-month": () => {
    calendarDate = new Date();
    renderContent();
  },
  "unlock-vault": unlockVault,
  "lock-vault": lockVault,
  "new-secret": () =>
    modal(
      "보관함 계정 추가",
      field("표시 이름", "name") +
        field("아이디 / 이메일", "username") +
        field("비밀번호 / 토큰", "secret", "", "password"),
      async (form) => {
        vaultItems.push(Object.fromEntries(form));
        await encryptVault();
        renderContent();
      },
    ),
  sticky: () => {
    sticky = selected;
    data.stickyView = { ...data.stickyView, page: selected };
    changed();
    renderSticky();
  },
  "close-sticky": () => {
    sticky = null;
    data.stickyView = { ...data.stickyView, page: null };
    changed();
    window.DIMStickyDestroy?.();
    $(
      !me
        ? '#auth-entry [data-action="login"]'
        : /^\/portal\//.test(location.pathname)
          ? "#customer-portal"
          : view === "pages"
            ? "#page-title"
            : "#content",
    )?.focus({
      preventScroll: true,
    });
  },
};
// Account-backed page actions use the same API as autosave.
const demoPageActions = Object.fromEntries(
  ["space", "history", "duplicate", "move-page", "delete-page"].map((k) => [
    k,
    actions[k],
  ]),
);
actions["choose-page-file"] = () => $("#import-file")?.click();
actions["review-save-conflict"] = showSaveConflict;
actions["review-save-expiry"] = showExpiredSession;
actions["retry-save"] = async () => {
  if (conflict || authExpired || !me) return;
  clearTimeout(saveTimer);
  await save();
  if (!saveFailure && !dirty)
    $(
      !me
        ? '#auth-entry [data-action="login"]'
        : /^\/portal\//.test(location.pathname)
          ? "#customer-portal"
          : view === "pages"
            ? "#page-title"
            : "#content",
    )?.focus({
      preventScroll: true,
    });
};
window.addEventListener("resize", () => {
  $('[data-action="page-drawer"]')?.setAttribute(
    "aria-expanded",
    String(innerWidth > 760 || !!$(".page-tree.drawer-open")),
  );
});
window.addEventListener("online", () => {
  if (saveFailure && dirty && me && !conflict && !authExpired) {
    clearTimeout(saveTimer);
    save().catch(() => {});
  }
});
actions["page-drawer"] = () => {
  if (innerWidth > 760) {
    $(".page-tree button")?.focus();
    return;
  }
  const open = $(".page-tree").classList.toggle("drawer-open");
  $('[data-action="page-drawer"]')?.setAttribute("aria-expanded", String(open));
  if (open) $(".page-tree .tree-page.selected, .page-tree .tree-page")?.focus();
};
actions["page-info"] = () => {
  infoOpen = !infoOpen;
  $(".page-info").hidden = !infoOpen;
  $('[data-action="page-info"]')?.setAttribute(
    "aria-expanded",
    String(infoOpen),
  );
};
actions.space = () =>
  modal(
    "새 스페이스",
    field("스페이스 이름", "name") +
      '<label class="field">색상<select name="color">' +
      colors.map((c) => `<option>${c}</option>`).join("") +
      "</select></label>",
    async (form) => {
      const body = Object.fromEntries(form);
      if (me) await pageOperation("/api/spaces", "POST", body);
      else {
        data.spaces.push({ id: uid(), ...body });
        changed();
      }
      shell();
    },
  );
actions["manage-spaces"] = () => {
  modal(
    "스페이스 관리",
    data.spaces
      .map(
        (s) =>
          `<div class="history-row"><span>${escapeHtml(s.name)}</span><div><button type="button" data-edit-space="${s.id}">수정</button><button type="button" data-order-space="${s.id}">위로</button><button type="button" data-trash-space="${s.id}">삭제</button></div></div>`,
      )
      .join("") + button("새 스페이스", "space", "primary"),
    null,
  );
  $("#modal")
    .querySelectorAll("[data-edit-space]")
    .forEach(
      (b) =>
        (b.onclick = () => {
          const s = data.spaces.find((s) => s.id === b.dataset.editSpace);
          modal(
            "스페이스 수정",
            field("이름", "name", s.name) +
              '<label class="field">색상<select name="color">' +
              colors
                .map(
                  (c) =>
                    `<option ${s.color === c ? "selected" : ""}>${c}</option>`,
                )
                .join("") +
              "</select></label>",
            async (f) => {
              if (me)
                await pageOperation("/api/spaces/" + s.id, "PATCH", {
                  revision: s.revision,
                  ...Object.fromEntries(f),
                });
              else {
                Object.assign(s, Object.fromEntries(f));
                changed();
              }
              shell();
            },
          );
        }),
    );
  $("#modal")
    .querySelectorAll("[data-order-space]")
    .forEach(
      (b) =>
        (b.onclick = async () => {
          try {
            const i = data.spaces.findIndex(
              (s) => s.id === b.dataset.orderSpace,
            );
            if (i < 1) return;
            const s = data.spaces[i];
            if (me) {
              await pageOperation("/api/spaces/" + s.id, "PATCH", {
                revision: s.revision,
                position: i - 1,
              });
            } else {
              data.spaces.splice(i, 1);
              data.spaces.splice(i - 1, 0, s);
              changed();
            }
            shell();
            actions["manage-spaces"]();
          } catch (e) {
            toast(e.message);
          }
        }),
    );
  $("#modal")
    .querySelectorAll("[data-trash-space]")
    .forEach(
      (b) =>
        (b.onclick = () => {
          const s = data.spaces.find((s) => s.id === b.dataset.trashSpace);
          modal(
            "스페이스 삭제",
            "<p>스페이스의 모든 페이지와 연결 업무·일정을 휴지통으로 이동합니다.</p>",
            async () => {
              if (!me)
                throw new Error(
                  "스페이스 삭제는 로그인 후 사용할 수 있습니다.",
                );
              await pageOperation("/api/spaces/" + s.id, "DELETE", {
                revision: s.revision,
              });
              shell();
            },
            "휴지통 이동",
          );
        }),
    );
};
actions.history = async () => {
  if (!me) return demoPageActions.history();
  await flushChanges();
  const p = data.pages.find((p) => p.id === selected);
  const versions = await request("/api/pages/" + p.id + "/revisions");
  modal(
    "변경 이력",
    '<p class="quiet">서버에 저장된 버전을 비교하고 새 버전으로 복원합니다.</p>' +
      versions
        .map(
          (v) =>
            `<div class="history-row"><span>버전 ${v.revision}<small>${escapeHtml(v.time)}</small></span><button type="button" data-version="${v.revision}">비교</button></div>`,
        )
        .join(""),
    null,
  );
  $("#modal")
    .querySelectorAll("[data-version]")
    .forEach(
      (b) =>
        (b.onclick = async () => {
          try {
            const old = await request(
                "/api/pages/" + p.id + "/revisions/" + b.dataset.version,
              ),
              version = Number(b.dataset.version);
            const lines = (text, other) => {
              const different = new Set(other.split("\n"));
              return text
                .split("\n")
                .map(
                  (line) =>
                    `<span class="${different.has(line) ? "" : "diff-line"}">${escapeHtml(line) || " "}</span>`,
                )
                .join("");
            };
            modal(
              "버전 " + version + " 비교",
              `<div class="version-diff"><section><h3>이전: ${escapeHtml(old.page.title)}</h3><pre>${lines(old.page.body, p.body)}</pre></section><section><h3>현재: ${escapeHtml(p.title)}</h3><pre>${lines(p.body, old.page.body)}</pre></section></div>`,
              async () => {
                await pageOperation("/api/pages/" + p.id + "/restore", "POST", {
                  revision: p.revision,
                  version,
                });
                shell();
              },
              "이 버전으로 복원",
            );
          } catch (e) {
            toast(e.message);
          }
        }),
    );
};
actions.duplicate = async () => {
  if (!me) return demoPageActions.duplicate();
  const p = data.pages.find((p) => p.id === selected);
  await flushChanges();
  const copy = await pageOperation(
    "/api/pages/" + p.id + "/duplicate",
    "POST",
    { revision: p.revision },
  );
  $("#modal").close();
  openPage(copy.id);
};
actions["move-page"] = () => {
  if (!me) return demoPageActions["move-page"]();
  const p = data.pages.find((p) => p.id === selected),
    descendants = new Set([p.id]);
  let n;
  do {
    n = descendants.size;
    data.pages
      .filter((x) => descendants.has(x.parent))
      .forEach((x) => descendants.add(x.id));
  } while (n !== descendants.size);
  modal(
    "페이지 이동",
    '<label class="field">스페이스<select name="space">' +
      data.spaces
        .map(
          (s) =>
            `<option value="${s.id}" ${s.id === p.space ? "selected" : ""}>${escapeHtml(s.name)}</option>`,
        )
        .join("") +
      '</select></label><label class="field">상위 페이지<select name="parent"></select></label>' +
      field("표시 순서 (0부터)", "position", p.position || 0, "number"),
    async (f) => {
      await flushChanges();
      await pageOperation("/api/pages/" + p.id + "/move", "POST", {
        revision: p.revision,
        space: f.get("space"),
        parent: f.get("parent") || null,
        position: Number(f.get("position")),
      });
      shell();
    },
  );
  const draw = () => {
    $("#modal [name=parent]").innerHTML =
      '<option value="">스페이스 최상위</option>' +
      data.pages
        .filter(
          (x) =>
            x.space === $("#modal [name=space]").value &&
            !descendants.has(x.id),
        )
        .map((x) => `<option value="${x.id}">${escapeHtml(x.title)}</option>`)
        .join("");
  };
  $("#modal [name=space]").onchange = draw;
  draw();
};
actions["delete-page"] = () => {
  if (!me) return demoPageActions["delete-page"]();
  modal(
    "페이지 삭제",
    "<p>하위 페이지와 연결 업무·일정을 함께 휴지통으로 이동합니다.</p>",
    async () => {
      const p = data.pages.find((p) => p.id === selected);
      await flushChanges();
      await pageOperation("/api/pages/" + p.id, "DELETE", {
        revision: p.revision,
      });
      shell();
    },
    "휴지통 이동",
  );
};
actions["onboarding-page"] = async () => {
  $("#modal").close();
  data.settings ||= {};
  data.settings.onboarded = true;
  changed();
  await newPage();
};
actions["onboarding-skip"] = () => {
  data.settings ||= {};
  data.settings.onboarded = true;
  changed();
  $("#modal").close();
  renderContent();
};

document.addEventListener("click", async (event) => {
  const el = event.target.closest("button, [data-view]");
  if (!el) return;
  const d = el.dataset;
  if (d.childOf) {
    try {
      await newPage(d.childOf);
    } catch (error) {
      toast(error.message);
    }
    return;
  }
  if (d.optionsFor) {
    openPage(d.optionsFor);
    actions["page-options"]();
    return;
  }
  if (d.project) {
    const p = (data.projects || []).find((p) => p.id === d.project);
    if (p) openPage(p.page);
    return;
  }
  if (d.qa) {
    openQA(d.qa);
    return;
  }
  if (d.dashboardFilter) {
    dashboardTaskFilter = d.dashboardFilter;
    renderContent();
    return;
  }
  if (d.portalStatus) {
    const status = $("#portal-status");
    if (status) {
      status.value =
        d.portalStatus === "전체 접수" ? "전체 상태" : d.portalStatus;
      filterPortalQA();
    }
    return;
  }
  if (d.treePrev || d.treeNext) {
    const space = d.treePrev || d.treeNext,
      state = treeWindows.get(space);
    if (state)
      state.offset = Math.max(0, state.offset + (d.treeNext ? 200 : -200));
    renderContent();
    const key = d.treeNext ? "data-tree-next" : "data-tree-prev";
    [...document.querySelectorAll("[" + key + "]")]
      .find((button) => button.getAttribute(key) === space)
      ?.focus();
    return;
  }
  if (d.fold) {
    collapsedPages.has(d.fold)
      ? collapsedPages.delete(d.fold)
      : collapsedPages.add(d.fold);
    rememberNavigation();
    renderContent();
    return;
  }
  if (d.view) {
    navigate(d.view);
    return;
  }
  if (d.page) {
    $("#modal").close();
    openPage(d.page);
    return;
  }
  if (d.space) {
    selected = data.pages.find((p) => p.space === d.space)?.id;
    navigate("pages");
    return;
  }
  if (d.closeTab) {
    openTabs = openTabs.filter((id) => id !== d.closeTab);
    if (selected === d.closeTab)
      selected = openTabs.at(-1) || data.pages[0]?.id;
    rememberNavigation();
    renderContent();
    return;
  }
  if (d.heading) {
    document
      .querySelectorAll(".tiptap h1,.tiptap h2,.tiptap h3")
      [Number(d.heading)]?.scrollIntoView({
        behavior: "smooth",
        block: "center",
      });
    return;
  }
  if (d.tab) {
    activeTab = d.tab;
    renderContent();
    return;
  }
  if (d.taskfilter) {
    taskFilter = d.taskfilter;
    renderContent();
    return;
  }
  if (d.registerItem) {
    try {
      if (!me) {
        toast("업무 연결은 로그인 후 사용할 수 있습니다.");
        return;
      }
      const item = d.registerItem;
      await flushChanges();
      const task = await taskOperation("/api/tasks", "POST", {
        page: selected,
        sourceItem: item,
      });
      renderContent();
      toast("업무에 연결했습니다.");
    } catch (e) {
      toast(e.message);
    }
    return;
  }
  if (d.complete) {
    const t = data.tasks.find((t) => t.id === d.complete);
    if (me) {
      try {
        await taskOperation("/api/tasks/" + t.id, "PATCH", {
          revision: t.revision,
          status: t.status === "완료" ? "진행 중" : "완료",
        });
        renderContent();
      } catch (e) {
        toast(e.message);
      }
      return;
    }
    t.status = t.status === "완료" ? "진행 중" : "완료";
    addNotification(
      "업무 상태가 변경되었습니다",
      t.title + " · " + t.status,
      t.page,
    );
    changed();
    renderContent();
    return;
  }
  if (d.editTask) {
    editTask(d.editTask);
    return;
  }
  if (d.date) {
    eventForm(d.date);
    return;
  }
  if (d.event) {
    eventForm(null, d.event, d.occurrence || null);
    return;
  }
  if (d.notification) {
    const n = data.notifications.find((n) => n.id === d.notification);
    if (me && data.notificationProtocol === 2) {
      try {
        await request("/api/notifications/" + n.id + "/read", {
          method: "POST",
          body: "{}",
        });
        n.read = true;
        if (n.page) openPage(n.page);
        else shell();
      } catch (error) {
        toast(error.message);
      }
      return;
    }
    n.read = true;
    changed();
    if (n.page) openPage(n.page);
    else shell();
    return;
  }
  if (d.format && editor) {
    const chain = editor.chain().focus();
    const commands = {
      H1: () => chain.toggleHeading({ level: 1 }).run(),
      H2: () => chain.toggleHeading({ level: 2 }).run(),
      H3: () => chain.toggleHeading({ level: 3 }).run(),
      번호: () => chain.toggleOrderedList().run(),
      "페이지 링크": internalLinkForm,
      B: () => chain.toggleBold().run(),
      I: () => chain.toggleItalic().run(),
      목록: () => chain.toggleBulletList().run(),
      체크: () => chain.toggleTaskList().run(),
      코드: () => chain.toggleCodeBlock().run(),
      표: () =>
        chain.insertTable({ rows: 3, cols: 3, withHeaderRow: true }).run(),
      인용: () => chain.toggleBlockquote().run(),
      구분선: () => chain.setHorizontalRule().run(),
      링크: () =>
        modal("링크 추가", field("URL", "url", "https://", "url"), (form) => {
          const url = form.get("url");
          if (!/^https?:\/\//i.test(url))
            throw new Error("HTTP 또는 HTTPS 주소를 입력하세요.");
          editor
            .chain()
            .focus()
            .extendMarkRange("link")
            .setLink({ href: url })
            .run();
        }),
    };
    commands[d.format]?.();
    return;
  }
  if (!d.action) return;
  const action = d.action;
  try {
    if (actions[action]) return await actions[action]();
    if (action.startsWith("restore-")) {
      const p = data.pages.find((p) => p.id === selected),
        h = structuredClone(p.history[Number(action.slice(8))]);
      p.history.push({
        body: p.body,
        content: structuredClone(p.content || null),
        title: p.title,
        time: Date.now(),
      });
      p.body = h.body;
      p.content = h.content || null;
      p.title = h.title;
      p.updated = today();
      changed();
      $("#modal").close();
      renderContent();
    }
    if (action.startsWith("untrash-") && me) {
      await pageOperation(
        "/api/trash/" + action.slice(8) + "/restore",
        "POST",
        {},
      );
      $("#modal").close();
      shell();
      return;
    }
    if (action.startsWith("untrash-")) {
      const index = data.trash.findIndex((t) => t.id === action.slice(8)),
        t = data.trash[index];
      const restoredIds = new Set(t.pages.map((p) => p.id));
      t.pages.forEach((p) => {
        if (
          p.parent &&
          !restoredIds.has(p.parent) &&
          !data.pages.some((x) => x.id === p.parent)
        )
          p.parent = null;
      });
      data.pages.push(...t.pages);
      data.tasks.push(...t.tasks);
      data.events.push(...t.events);
      data.trash.splice(index, 1);
      changed();
      $("#modal").close();
      shell();
    }
    if (action.startsWith("delete-task-") && me) {
      const task = data.tasks.find((t) => t.id === action.slice(12));
      await taskOperation("/api/tasks/" + task.id, "DELETE", {
        revision: task.revision,
      });
      $("#modal").close();
      shell();
      return;
    }
    if (action.startsWith("delete-task-")) {
      data.tasks = data.tasks.filter((t) => t.id !== action.slice(12));
      changed();
      $("#modal").close();
      shell();
    }
    if (action.startsWith("delete-event-")) {
      data.events = data.events.filter((t) => t.id !== action.slice(13));
      changed();
      $("#modal").close();
      shell();
    }
    if (action.startsWith("copy-secret-")) {
      await window.DIMCopySecret?.(Number(action.slice(12)));
    }
    if (action.startsWith("delete-secret-")) {
      await encryptVault(
        vaultItems.filter((_, i) => i !== Number(action.slice(14))),
      );
      renderContent();
    }
  } catch (error) {
    toast(error.message);
  }
});
document.addEventListener("dragstart", (event) => {
  const page = event.target.closest(".tree-page");
  if (page) event.dataTransfer.setData("text/plain", page.dataset.page);
});
document.addEventListener("dragover", (event) => {
  if (event.target.closest(".tree-page")) event.preventDefault();
});
document.addEventListener("drop", async (event) => {
  const target = event.target.closest(".tree-page");
  if (!target) return;
  event.preventDefault();
  const source = data.pages.find(
    (page) => page.id === event.dataTransfer.getData("text/plain"),
  );
  const parent = data.pages.find((page) => page.id === target.dataset.page);
  if (!source || !parent || source.space !== parent.space)
    return toast("같은 스페이스 안에서 이동하세요.");
  let ancestor = parent;
  while (ancestor) {
    if (ancestor.id === source.id)
      return toast("자신의 하위 페이지로 이동할 수 없습니다.");
    ancestor = data.pages.find((page) => page.id === ancestor.parent);
  }
  if (me) {
    try {
      await pageOperation("/api/pages/" + source.id + "/move", "POST", {
        revision: source.revision,
        parent: parent.id,
        space: parent.space,
      });
      renderContent();
    } catch (e) {
      toast(e.message);
    }
    return;
  }
  source.parent = parent.id;
  collapsedPages.delete(parent.id);
  changed();
  renderContent();
});
document.addEventListener("input", (event) => {
  if (event.target.id === "page-tags") {
    const p = data.pages.find((p) => p.id === selected);
    p.tags = event.target.value
      .split(",")
      .map((t) => t.trim())
      .filter(Boolean);
    changed();
    return;
  }
  if (event.target.id === "page-title" || event.target.id === "page-body") {
    const p = data.pages.find((p) => p.id === selected);
    recordHistory(p);
    p[event.target.id === "page-title" ? "title" : "body"] = event.target.value;
    p.updated = today();
    changed();
    updateSaved("편집 중…");
  }
});
document.addEventListener("change", async (event) => {
  if (event.target.id === "import-file") {
    const file = event.target.files[0];
    if (!file) return;
    if (file.size > 1_000_000) return toast("1MB 이하의 파일을 선택하세요.");
    try {
      const text = await file.text();
      await newPage(null, null, {
        title: file.name.replace(/\.(md|txt)$/i, ""),
        body: text,
        ...(/\.txt$/i.test(file.name)
          ? {
              content: {
                type: "doc",
                content: text.split(/\r?\n/).map((line) => ({
                  type: "paragraph",
                  ...(line ? { content: [{ type: "text", text: line }] } : {}),
                })),
              },
            }
          : {}),
      });
      renderContent();
      toast("페이지를 가져왔습니다.");
    } catch (error) {
      toast(error.message);
    }
  }
});
document.addEventListener("keydown", (event) => {
  if (event.key === "Escape" && !$("#modal").open) {
    if ($(".sidebar.mobile-open")) {
      actions.menu();
      $('[data-action="menu"]')?.focus();
    } else if ($(".page-tree.drawer-open")) {
      actions["page-drawer"]();
      $('[data-action="page-drawer"]')?.focus();
    }
  }
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "k") {
    event.preventDefault();
    if (!me || /^\/portal\//.test(location.pathname)) return;
    if (!$("#modal").open || $("#search-query")) searchModal();
  }
});
document.addEventListener("visibilitychange", () => {
  if (document.hidden) lockVault();
});
window.addEventListener("beforeunload", (event) => {
  if ((dirty || saving || pageBusy) && (me || authExpired)) {
    event.preventDefault();
    event.returnValue = "";
  }
});

function filterPortalQA() {
  const query = $("#portal-search")?.value.toLowerCase() || "";
  const status = $("#portal-status")?.value || "전체 상태";
  const items = (data.qas || []).filter(
    (q) =>
      (q.title + " " + q.number).toLowerCase().includes(query) &&
      (status === "전체 상태" || q.status === status),
  );
  if ($("#portal-qa-table"))
    $("#portal-qa-table").innerHTML = qaTable(items.slice(0, 4));
}
document.addEventListener("input", (event) => {
  if (event.target.id === "portal-search") filterPortalQA();
});
document.addEventListener("change", (event) => {
  if (event.target.id === "portal-status") filterPortalQA();
});
document.addEventListener("submit", (event) => {
  if (event.target.id !== "portal-qa-form") return;
  event.preventDefault();
  if (!data.pages.length) return toast("먼저 페이지를 만들어 주세요.");
  const form = new FormData(event.target);
  data.qas ||= [];
  const qa = {
    id: uid(),
    number: "QA-" + String(100 + data.qas.length).padStart(3, "0"),
    title: form.get("title"),
    description: form.get("description"),
    type: form.get("type"),
    status: "처리 중",
    received: today().slice(5).replace("-", "/"),
    updated: today().slice(5).replace("-", "/"),
    page: selected || data.pages[0].id,
  };
  const project = data.projects?.[0];
  if (project) {
    qa.project = project.id;
    project.qa += 1;
  }
  data.qas.unshift(qa);
  addNotification(qa.number + " QA가 접수되었습니다", qa.title, qa.page);
  changed();
  shell();
  toast(qa.number + " 접수가 완료되었습니다.");
});
async function boot() {
  let mfaPending = false;
  try {
    await loadAccount();
  } catch (error) {
    if (error.status === 428) mfaPending = true;
    else if (error.status !== 401) toast(error.message);
  }
  if (me && new URLSearchParams(location.search).has("page")) view = "pages";
  if (me?.operator && location.pathname === "/admin") view = "admin";
  shell();
  if (mfaPending) {
    window.DIMMemberMfaChallenge?.();
    return;
  }
  const url = new URL(location.href);
  const verify = url.searchParams.get("verify"),
    reset = url.searchParams.get("reset");
  if (!me && !verify && !reset) {
    if (url.pathname === "/register") authModal(true);
    if (url.pathname !== "/register" && url.pathname !== "/forgot-password")
      authModal(false);
    if (url.pathname === "/forgot-password") requestAuthLink(true);
  }
  if (verify || reset) {
    history.replaceState({}, "", url.pathname);
    authTokenForm(reset || verify, !!reset);
  }
}
boot();

document.addEventListener(
  "click",
  (event) => {
    const link = event.target.closest("a[href]");
    if (!link) return;
    const url = new URL(link.href, location.origin);
    if (url.origin === location.origin && url.searchParams.has("page")) {
      event.preventDefault();
      event.stopPropagation();
      openPage(url.searchParams.get("page"));
    }
  },
  true,
);
