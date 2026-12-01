"use strict";
(() => {
  let generation = 0;
  const guard = (owner, ticket) => {
    if (me?.id !== owner || generation !== ticket || document.hidden)
      throw Error("표시 상태가 변경되었습니다. 다시 시도하세요.");
  };
  window.DIMAttachmentsReset = () => {
    generation++;
    if ($("#modal [data-attachment-form]")) {
      $("#modal").replaceChildren();
      $("#modal").close();
    }
  };
  function ownModal(title, body, submit, label) {
    let completed = false;
    modal(
      title,
      body,
      submit
        ? async (form) => {
            await submit(form);
            completed = true;
          }
        : null,
      label,
    );
    const form = $("#modal-form"),
      dialog = $("#modal");
    form.dataset.attachmentForm = "true";
    const clear = () => {
      if (dialog.open && form.isConnected) return;
      if (!completed && form.isConnected) generation++;
      form.onsubmit = null;
      for (const input of form.querySelectorAll("input")) {
        input.value = "";
        input.removeAttribute("value");
      }
      form.replaceChildren();
      dialog.removeEventListener("close", clear);
    };
    dialog.addEventListener("close", clear);
  }
  async function show(page) {
    if (!me) return authModal(false);
    if (!page) return toast("첨부할 페이지를 선택하세요.");
    await flushChanges();
    const owner = me.id,
      ticket = generation,
      items = await request("/api/pages/" + page + "/attachments");
    guard(owner, ticket);
    ownModal(
      "암호화 첨부",
      "<p>원본 최대 4 MiB · 페이지당 20건. 파일 이름/내용을 별도 비밀번호로 암호화합니다. 비밀번호 분실 시 복구할 수 없습니다. 공유·내보내기·복제에는 포함하지 않으므로 별도 다운로드하세요.</p>" +
        button("파일 암호화하여 첨부", "upload-attachment", "subtle") +
        items
          .map(
            (item) =>
              '<section class="template-card"><h3>' +
              escapeHtml(item.label) +
              "</h3><p>암호문 " +
              Math.ceil(item.size / 1024) +
              ' KiB</p><button type="button" data-attachment-open="' +
              escapeHtml(item.id) +
              '">복호화하여 저장</button><button type="button" data-attachment-delete="' +
              escapeHtml(item.id) +
              '" data-attachment-digest="' +
              escapeHtml(item.digest) +
              '">삭제</button></section>',
          )
          .join(""),
      null,
    );
    actions["upload-attachment"] = () => {
      let envelope = null,
        uploadId = uid();
      ownModal(
        "파일 암호화하여 첨부",
        '<label class="field">파일<input type="file" name="file" required></label>' +
          field("표시명 (서버에 보이는 일반 이름)", "label", "암호화 첨부") +
          field("파일 전용 비밀번호 (12~128자)", "password", "", "password") +
          field("파일 비밀번호 확인", "confirmation", "", "password"),
        async (form) => {
          guard(owner, ticket);
          if (form.get("password") !== form.get("confirmation"))
            throw Error("파일 비밀번호가 일치하지 않습니다.");
          const file = form.get("file");
          if (!file?.size || file.size > 4 * 1024 * 1024)
            throw Error("0바이트 초과 4 MiB 이하 파일을 선택하세요.");
          if (!envelope) {
            envelope = await window.DIMAttachment.encryptAttachment(
              {
                name: file.name,
                type: file.type,
                bytes: new Uint8Array(await file.arrayBuffer()),
              },
              form.get("password"),
            );
          }
          guard(owner, ticket);
          await request("/api/pages/" + page + "/attachments/" + uploadId, {
            method: "PUT",
            body: JSON.stringify({ label: form.get("label"), envelope }),
          });
          guard(owner, ticket);
          envelope = null;
          setTimeout(() => show(page), 0);
        },
        "암호화하여 저장",
      );
      for (const input of $("#modal").querySelectorAll("[type=password]")) {
        input.minLength = 12;
        input.maxLength = 128;
        input.autocomplete = "new-password";
      }
      $("#modal [name=label]").maxLength = 80;
      for (const input of $("#modal").querySelectorAll("input"))
        input.addEventListener("input", () => {
          envelope = null;
          uploadId = uid();
        });
    };
  }
  actions["attachments"] = () => show(selected);
  document.addEventListener("click", (event) => {
    const control = event.target.closest(
      "[data-attachment-open],[data-attachment-delete]",
    );
    if (!control) return;
    const owner = me?.id,
      ticket = generation,
      page = selected,
      id = control.dataset.attachmentOpen || control.dataset.attachmentDelete;
    if (control.dataset.attachmentDelete)
      return ownModal(
        "첨부 삭제",
        "<p>첨부 암호문을 삭제합니다. 필요한 원본은 먼저 다운로드하세요.</p>",
        async () => {
          guard(owner, ticket);
          await request("/api/attachments/" + id, {
            method: "DELETE",
            body: JSON.stringify({ digest: control.dataset.attachmentDigest }),
          });
          guard(owner, ticket);
          setTimeout(() => show(page), 0);
        },
        "삭제",
      );
    ownModal(
      "첨부 복호화",
      field("파일 전용 비밀번호", "password", "", "password"),
      async (form) => {
        guard(owner, ticket);
        const encrypted = await request("/api/attachments/" + id),
          file = await window.DIMAttachment.decryptAttachment(
            encrypted,
            form.get("password"),
          );
        guard(owner, ticket);
        download(file.name, file.bytes, "application/octet-stream");
        file.bytes.fill(0);
      },
      "원본 파일 저장",
    );
    $("#modal [name=password]").maxLength = 128;
  });
  document.addEventListener("visibilitychange", () => {
    if (document.hidden && $("#modal [data-attachment-form]"))
      window.DIMAttachmentsReset();
  });
})();
