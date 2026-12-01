"use strict";
(() => {
  let installPrompt = null,
    templates = [],
    generation = 0;
  const guard = (owner, ticket) => {
    if (me?.id !== owner || generation !== ticket)
      throw new Error("계정 또는 화면이 변경되었습니다. 다시 열어주세요.");
  };
  window.DIMEnhancementsReset = () => {
    generation++;
    templates = [];
    if ($("#modal [data-enhancement-form]")) {
      $("#modal").replaceChildren();
      $("#modal").close();
    }
  };
  const ownModal = (...args) => {
    modal(...args);
    $("#modal-form").dataset.enhancementForm = "true";
  };

  window.addEventListener("beforeinstallprompt", (event) => {
    event.preventDefault();
    installPrompt = event;
  });
  if ("serviceWorker" in navigator && window.isSecureContext)
    window.addEventListener("load", () => {
      navigator.serviceWorker
        .register("/service-worker.js", { updateViaCache: "none" })
        .catch(() => {});
    });
  window.DIMEnhancementsSettings = () =>
    '<section class="card settings-card"><h2>앱과 계정 관리</h2><div class="settings-line"><span><strong>DIMPage 설치</strong><small>지원 브라우저에서 독립 창으로 사용합니다. 오프라인에서는 연결 안내를 표시합니다.</small></span>' +
    button("앱 설치", "install-app", "subtle") +
    (me
      ? button("브라우저 알림 연결", "connect-push", "subtle") +
        button("브라우저 알림 해제", "disconnect-push", "subtle")
      : "") +
    "</div>" +
    (me
      ? '<div class="settings-line"><span><strong>회원 탈퇴</strong><small>즉시 접근 차단 · 7일 후 본 데이터 삭제 · 백업 최대 35일 보존</small></span>' +
        button("탈퇴 안내", "delete-account", "subtle") +
        "</div>"
      : "") +
    button("템플릿 열기", "templates", "subtle") +
    button("초대받은 페이지", "received-shares", "subtle") +
    (me ? button("로그인 2단계 인증", "member-mfa", "subtle") : "") +
    "</section>";
  actions["templates"] = async () => {
    if (!me) return authModal(false);
    const owner = me.id,
      ticket = generation;
    templates = await request("/api/templates");
    guard(owner, ticket);
    ownModal(
      "페이지 템플릿",
      "<p>기본 템플릿 또는 개인 사본에서 새 페이지를 만듭니다.</p>" +
        button("현재 페이지를 템플릿으로 저장", "save-template", "subtle") +
        templates
          .map(
            (t) =>
              '<section class="template-card"><h3>' +
              escapeHtml(t.name) +
              "</h3><p>" +
              escapeHtml(t.description) +
              '</p><button type="button" data-template-use="' +
              escapeHtml(t.id) +
              '">새 페이지 만들기</button>' +
              (t.builtin
                ? ""
                : '<button type="button" data-template-edit="' +
                  escapeHtml(t.id) +
                  '">갱신</button><button type="button" data-template-delete="' +
                  escapeHtml(t.id) +
                  '">삭제</button>') +
              "</section>",
          )
          .join(""),
      null,
    );
  };
  function saveTemplate(template = null) {
    if (!me) return authModal(false);
    if (!data.pages.length) return toast("먼저 원본 페이지를 만들어 주세요.");
    const owner = me.id,
      ticket = generation;
    ownModal(
      template ? "템플릿 갱신" : "개인 템플릿 저장",
      field(
        "템플릿 이름",
        "name",
        template?.name ||
          data.pages.find((p) => p.id === selected)?.title ||
          "새 템플릿",
      ) +
        field(
          "설명",
          "description",
          template?.description || "",
          "text",
          false,
        ) +
        '<label class="field">원본 페이지<select name="page">' +
        data.pages
          .map(
            (p) =>
              '<option value="' +
              escapeHtml(p.id) +
              '" ' +
              (p.id === selected ? "selected" : "") +
              ">" +
              escapeHtml(p.title) +
              "</option>",
          )
          .join("") +
        "</select></label><p>선택한 페이지의 저장된 블록·태그를 복사합니다. 보관함 참조·업무 연결·개인 페이지 링크는 제외합니다. 본문에 직접 쓴 비밀은 복사되므로 확인하세요.</p>",
      async (form) => {
        guard(owner, ticket);
        await flushChanges();
        guard(owner, ticket);
        await request("/api/templates/" + (template?.id || uid()), {
          method: "PUT",
          body: JSON.stringify({
            name: form.get("name"),
            description: form.get("description"),
            page: form.get("page"),
            ...(template ? { revision: template.revision } : {}),
          }),
        });
        guard(owner, ticket);
        setTimeout(() => actions.templates(), 0);
      },
      "저장",
    );
    $("#modal [name=name]").maxLength = 200;
    $("#modal [name=description]").maxLength = 1000;
  }
  actions["save-template"] = () => saveTemplate();
  document.addEventListener("click", async (event) => {
    const control = event.target.closest(
      "[data-template-use],[data-template-edit],[data-template-delete]",
    );
    if (!control) return;
    const id =
        control.dataset.templateUse ||
        control.dataset.templateEdit ||
        control.dataset.templateDelete,
      t = templates.find((t) => t.id === id);
    if (!t || !me) return;
    const owner = me.id,
      ticket = generation;
    if (control.hasAttribute("data-template-edit")) return saveTemplate(t);
    if (control.hasAttribute("data-template-delete"))
      return ownModal(
        "템플릿 삭제",
        "<p>" +
          escapeHtml(t.name) +
          " 템플릿만 삭제합니다. 이미 만든 페이지는 유지합니다.</p>",
        async () => {
          guard(owner, ticket);
          await request("/api/templates/" + id, {
            method: "DELETE",
            body: JSON.stringify({ revision: t.revision }),
          });
          guard(owner, ticket);
          setTimeout(() => actions.templates(), 0);
        },
        "삭제",
      );
    if (!data.spaces.length) return toast("먼저 스페이스를 만들어 주세요.");
    const pageId = uid();
    ownModal(
      "템플릿으로 페이지 만들기",
      "<h3>" +
        escapeHtml(t.name) +
        "</h3><p>" +
        escapeHtml(t.description) +
        '</p><label class="field">대상 스페이스<select name="space">' +
        data.spaces
          .map(
            (s) =>
              '<option value="' +
              escapeHtml(s.id) +
              '">' +
              escapeHtml(s.name) +
              "</option>",
          )
          .join("") +
        "</select></label>",
      async (form) => {
        guard(owner, ticket);
        await flushChanges();
        guard(owner, ticket);
        const p = await request("/api/templates/" + id + "/pages", {
          method: "POST",
          body: JSON.stringify({
            id: pageId,
            space: form.get("space"),
            revision: t.revision,
          }),
        });
        guard(owner, ticket);
        if (!data.pages.some((page) => page.id === p.id)) data.pages.push(p);
        selected = p.id;
        pageBases.set(p.id, { revision: p.revision, draft: pageDraft(p) });
        openTabs = [...new Set([...openTabs, p.id])];
        history.replaceState(null, "", "/?page=" + encodeURIComponent(p.id));
        rememberNavigation();
        navigate("pages");
        toast("템플릿으로 새 페이지를 만들었습니다.");
      },
      "만들기",
    );
  });
  actions["install-app"] = async () => {
    if (!installPrompt)
      return toast("브라우저 메뉴의 앱 설치 또는 홈 화면에 추가를 사용하세요.");
    const prompt = installPrompt;
    installPrompt = null;
    await prompt.prompt();
    await prompt.userChoice;
  };
  actions["delete-account"] = async () => {
    if (!me) return authModal(false);
    await flushChanges();
    const owner = me.id,
      policy = await request("/api/account/retention");
    if (me?.id !== owner) return;
    modal(
      "회원 탈퇴",
      "<p>탈퇴 즉시 모든 기기의 접근을 차단합니다. " +
        policy.deletionDelayDays +
        "일 후 페이지·업무·일정·보관함과 계정 정보를 삭제합니다.</p><p>백업은 생성 후 최대 " +
        policy.backupRetentionDays +
        "일 보존하며 복구 시 탈퇴 요청을 다시 적용합니다. 앱에서는 탈퇴 취소를 제공하지 않습니다.</p><p>필요한 데이터는 먼저 내보내세요. 삭제 후에는 복구할 수 없습니다.</p>" +
        field("현재 로그인 비밀번호", "password", "", "password") +
        field("확인 문구: 탈퇴", "confirmation"),
      async (form) => {
        if (me?.id !== owner) throw new Error("계정이 변경되었습니다.");
        const receipt = await request("/api/account/deletion", {
          method: "POST",
          body: JSON.stringify({
            password: form.get("password"),
            confirmation: form.get("confirmation"),
          }),
        });
        form.set("password", "");
        endLocalSession();
        setTimeout(
          () =>
            modal(
              "탈퇴 접수 완료",
              "<p>현재 계정의 접근을 차단했습니다.</p><p>본 데이터 삭제 예정: " +
                escapeHtml(
                  new Date(receipt.deleteAfter).toLocaleString("ko-KR"),
                ) +
                "</p><p>백업은 생성 후 최대 35일 보존합니다.</p>",
              null,
            ),
          0,
        );
      },
      "탈퇴 요청",
    );
    $("#modal [name=password]").autocomplete = "current-password";
  };
})();
