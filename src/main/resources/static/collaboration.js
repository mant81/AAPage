"use strict";
(() => {
  let generation = 0,
    instance = null,
    draftDirty = false,
    copied = false;
  const guard = (owner, ticket) => {
    if (owner !== me?.id || ticket !== generation)
      throw new Error("계정이 변경되었습니다. 다시 열어주세요.");
  };
  function release() {
    instance?.destroy();
    instance = null;
    draftDirty = false;
    copied = false;
  }
  window.DIMCollaborationReset = () => {
    generation++;
    release();
    if ($("#modal [data-collaboration-form]")) {
      $("#modal").replaceChildren();
      $("#modal").close();
    }
  };
  function ownModal(...args) {
    release();
    modal(...args);
    const form = $("#modal-form"),
      dialog = $("#modal");
    form.dataset.collaborationForm = "true";
    const closed = () => {
      if (dialog.open && form.isConnected) return;
      release();
      form.onsubmit = null;
      for (const field of form.querySelectorAll("input,textarea"))
        field.value = "";
      form.replaceChildren();
      dialog.removeEventListener("close", closed);
    };
    dialog.addEventListener("close", closed);
  }
  async function received() {
    if (!me) return authModal(false);
    const owner = me.id,
      ticket = generation;
    const items = await request("/api/shares");
    guard(owner, ticket);
    ownModal(
      "초대받은 페이지",
      "<p>수락한 페이지의 제목과 본문만 공유합니다. 보관함과 다른 페이지는 공유되지 않습니다.</p>" +
        (items.length
          ? items
              .map(
                (s) =>
                  '<section class="template-card"><h3>' +
                  escapeHtml(s.state === "ACCEPTED" ? s.title : "페이지 초대") +
                  "</h3><p>" +
                  escapeHtml(s.ownerName) +
                  " 님의 초대</p>" +
                  (s.state === "ACCEPTED"
                    ? '<button type="button" data-share-open="' +
                      escapeHtml(s.id) +
                      '">공유 편집</button>'
                    : '<button type="button" data-share-accept="' +
                      escapeHtml(s.id) +
                      '">초대 수락</button>') +
                  '<button type="button" data-share-leave="' +
                  escapeHtml(s.id) +
                  '">나가기</button></section>',
              )
              .join("")
          : "<p>현재 초대받은 페이지가 없습니다.</p>"),
      null,
    );
  }
  actions["received-shares"] = received;
  async function manage(pageId) {
    if (!me) return authModal(false);
    if (!pageId) return toast("공유할 페이지를 선택하세요.");
    await flushChanges();
    const owner = me.id,
      ticket = generation,
      items = await request(
        "/api/pages/" + encodeURIComponent(pageId) + "/shares",
      );
    guard(owner, ticket);
    ownModal(
      "선택 페이지 공유",
      "<p>이메일 인증을 마친 회원을 초대합니다. 수락하면 이 페이지의 제목·본문을 편집할 수 있습니다. 본문에 직접 쓴 비밀도 공유됩니다. 보관함·하위 페이지·첨부는 공유하지 않습니다.</p>" +
        field("초대할 회원 이메일", "email", "", "email") +
        items
          .map(
            (s) =>
              '<div class="settings-line"><span>' +
              escapeHtml(s.email) +
              " · " +
              (s.state === "ACCEPTED" ? "수락됨" : "수락 대기") +
              '</span><button type="button" data-share-revoke="' +
              escapeHtml(s.id) +
              '" data-share-page="' +
              escapeHtml(pageId) +
              '">철회</button></div>',
          )
          .join(""),
      async (form) => {
        guard(owner, ticket);
        await request("/api/pages/" + encodeURIComponent(pageId) + "/shares", {
          method: "POST",
          body: JSON.stringify({ email: form.get("email") }),
        });
        guard(owner, ticket);
        setTimeout(() => manage(pageId), 0);
      },
      "초대",
    );
  }
  actions["manage-shares"] = () => manage(selected);
  async function edit(id) {
    const owner = me?.id,
      ticket = generation,
      page = await request("/api/shares/" + id + "/page");
    guard(owner, ticket);
    ownModal(
      "공유 페이지 편집",
      field("페이지 제목", "title", page.title) +
        '<p>같은 버전을 동시에 수정하면 저장 충돌을 알리고 입력을 보존합니다. 개인 페이지 링크는 텍스트로 표시합니다.</p><div id="shared-editor" class="shared-editor"></div><div class="auth-links"><button type="button" id="shared-copy">내 초안 파일 저장</button><button type="button" id="shared-reload">최신본 다시 열기</button></div>',
      async (form) => {
        guard(owner, ticket);
        const draft = {
          revision: page.revision,
          title: form.get("title"),
          body: instance.getMarkdown(),
          content: instance.getJSON(),
        };
        await request("/api/shares/" + id + "/page", {
          method: "PATCH",
          body: JSON.stringify(draft),
        });
        guard(owner, ticket);
        draftDirty = false;
        toast("공유 페이지를 저장했습니다.");
      },
      "공유 내용 저장",
    );
    instance = window.createDIMEditor(
      $("#shared-editor"),
      page,
      () => {
        draftDirty = true;
        copied = false;
      },
      { slash: false },
    );
    $("#modal [name=title]").maxLength = 200;
    $("#modal [name=title]").oninput = () => {
      draftDirty = true;
      copied = false;
    };
    $("#shared-copy").onclick = () => {
      download(
        ($("#modal [name=title]").value || "공유 초안") + ".md",
        instance.getMarkdown(),
        "text/markdown",
      );
      copied = true;
      toast("현재 초안을 파일로 저장했습니다.");
    };
    $("#shared-reload").onclick = () => {
      if (draftDirty && !copied)
        return toast("먼저 내 초안을 파일로 저장하세요.");
      edit(id).catch((e) => toast(e.message));
    };
  }
  document.addEventListener("click", async (event) => {
    const control = event.target.closest(
      "[data-share-open],[data-share-accept],[data-share-leave],[data-share-revoke]",
    );
    if (!control) return;
    const owner = me?.id,
      ticket = generation;
    try {
      if (control.dataset.shareOpen)
        return await edit(control.dataset.shareOpen);
      if (control.dataset.shareAccept) {
        await request(
          "/api/shares/" + control.dataset.shareAccept + "/accept",
          { method: "POST", body: "{}" },
        );
        guard(owner, ticket);
        return await received();
      }
      const id = control.dataset.shareLeave || control.dataset.shareRevoke;
      ownModal(
        control.dataset.shareRevoke ? "공유 철회" : "공유 나가기",
        "<p>현재 초대/공유 권한을 제거합니다. 원본 페이지는 유지합니다.</p>",
        async () => {
          guard(owner, ticket);
          await request("/api/shares/" + id, { method: "DELETE" });
          guard(owner, ticket);
          setTimeout(
            () =>
              control.dataset.sharePage
                ? manage(control.dataset.sharePage)
                : received(),
            0,
          );
        },
        "권한 제거",
      );
    } catch (e) {
      toast(e.message);
    }
  });
  window.addEventListener("beforeunload", (event) => {
    if (draftDirty) {
      event.preventDefault();
      event.returnValue = "";
    }
  });
})();
