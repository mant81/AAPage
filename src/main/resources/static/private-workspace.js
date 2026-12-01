"use strict";
(() => {
  const categories = {
    ssh: "서버 / SSH",
    database: "DB",
    web: "웹",
    api: "API / 토큰",
    note: "보안 메모",
    custom: "사용자 정의",
  };
  const lockedView = vaultView;
  let stickyEditor = null,
    stickyPage = null,
    dragging = null;
  const colors = {
    yellow: "노랑",
    purple: "보라",
    green: "초록",
    blue: "파랑",
  };
  const needKey = () => {
    if (!vaultKey || document.hidden)
      throw new Error("보관함 잠금을 해제하세요.");
  };
  function privateModal(title, body, submit, label = "저장") {
    modal(title, body, submit, label);
    const form = $("#modal-form"),
      dialog = $("#modal");
    form.dataset.vaultForm = "true";
    form.autocomplete = "off";
    const clear = () => {
      if (dialog.open && form.isConnected) return;
      for (const input of form.querySelectorAll("input,textarea"))
        input.value = "";
      form.replaceChildren();
      dialog.removeEventListener("close", clear);
    };
    dialog.addEventListener("close", clear);
  }
  window.DIMVaultClear = () => {
    const form = $("#modal [data-vault-form]");
    if (form) {
      for (const input of form.querySelectorAll("input,textarea"))
        input.value = "";
      form.replaceChildren();
      $("#modal").close();
    }
  };
  function refreshReferences() {
    if (view === "pages" && $(".page-info"))
      $(".page-info").outerHTML = pageInfo();
  }
  const safeId = (id) =>
    typeof id === "string" &&
    /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(id);
  async function assignIds() {
    needKey();
    const seen = new Set();
    const items = vaultItems.map((item) => {
      const id =
        safeId(item.id) && !seen.has(item.id) ? item.id : crypto.randomUUID();
      seen.add(id);
      return { ...item, id };
    });
    if (items.some((item, i) => item.id !== vaultItems[i].id))
      await encryptVault(items);
  }
  vaultView = () => {
    if (!vaultKey) return lockedView();
    return (
      heading(
        "PRIVATE VAULT",
        "계정 보관함",
        "목록과 모든 필드는 암호화하여 저장합니다.",
        button("마스터 변경", "change-master", "subtle") +
          button("복구키 재발급", "renew-recovery", "subtle") +
          button("보관함 잠금", "lock-vault", "subtle", "vault"),
      ) +
      '<section class="card vault-open"><div class="card-heading"><h2>보관된 계정 <span>' +
      vaultItems.length +
      "</span></h2>" +
      button("계정 추가", "new-secret", "primary", "plus") +
      "</div>" +
      (vaultItems
        .map((item, i) => {
          actions["edit-secret-" + i] = () => editSecret(i);
          actions["show-secret-" + i] = () => showSecret(i);
          return (
            '<div class="vault-item"><span class="stat-icon purple">' +
            icon("vault") +
            "</span><span><strong>" +
            escapeHtml(item.name) +
            "</strong><small>" +
            escapeHtml(categories[item.category] || "웹") +
            " · " +
            escapeHtml(item.username || "") +
            '</small></span><div class="vault-item-actions">' +
            button("보기", "show-secret-" + i, "subtle") +
            button("수정", "edit-secret-" + i, "subtle") +
            button("비밀값 복사", "copy-secret-" + i, "subtle") +
            button("삭제", "remove-secret-" + i, "text-button") +
            "</div></div>"
          );
        })
        .join("") ||
        empty(
          "vault",
          "아직 보관된 계정이 없어요",
          "새 계정을 추가해 보세요.",
        )) +
      "</section>"
    );
  };
  function customRow(value = {}) {
    const row = document.createElement("div");
    row.className = "vault-custom-row";
    row.innerHTML =
      '<input aria-label="사용자 필드 이름" maxlength="100" placeholder="필드 이름" value="' +
      escapeHtml(value.name || "") +
      '"><input aria-label="사용자 필드 값" type="password" maxlength="4000" placeholder="비밀값" value="' +
      escapeHtml(value.value || "") +
      '"><button type="button" aria-label="사용자 필드 제거">×</button>';
    row.querySelector("button").onclick = () => {
      for (const input of row.querySelectorAll("input")) input.value = "";
      row.remove();
    };
    return row;
  }
  function editSecret(index) {
    needKey();
    const original = index == null ? null : vaultItems[index];
    if (index != null && !original) throw new Error("항목을 찾을 수 없습니다.");
    const generation = vaultGeneration,
      key = vaultKey;
    const itemId = original?.id || crypto.randomUUID();
    privateModal(
      original ? "보관함 계정 수정" : "보관함 계정 추가",
      '<label class="field">범주<select name="category">' +
        Object.entries(categories)
          .map(
            ([key, label]) =>
              '<option value="' +
              key +
              '" ' +
              ((original?.category || "web") === key ? "selected" : "") +
              ">" +
              label +
              "</option>",
          )
          .join("") +
        "</select></label>" +
        field("표시 이름", "name", original?.name || "") +
        field(
          "아이디 / 이메일",
          "username",
          original?.username || "",
          "text",
          false,
        ) +
        field(
          "비밀번호 / 토큰",
          "secret",
          original?.secret || "",
          "password",
          false,
        ) +
        '<div class="vault-form-tools"><button type="button" id="generate-secret">비밀값 생성 (24자)</button><button type="button" id="reveal-edit-secret">비밀값 표시</button></div>' +
        '<label class="field">보안 메모<textarea name="notes" maxlength="10000">' +
        escapeHtml(original?.notes || "") +
        '</textarea></label><div class="field"><span>사용자 정의 비밀 필드 (최대 20개)</span><div id="vault-custom-fields"></div><button type="button" id="add-vault-field">필드 추가</button></div>',
      async (form) => {
        needKey();
        if (
          generation !== vaultGeneration ||
          key !== vaultKey ||
          (original && vaultItems[index] !== original)
        )
          throw new Error("보관함 상태가 변경되었습니다.");
        const name = String(form.get("name")).trim();
        if (!name || name.length > 200)
          throw new Error("표시 이름은 1~200자로 입력하세요.");
        const fields = Array.from($("#vault-custom-fields").children, (row) => {
          const [name, value] = row.querySelectorAll("input");
          if (!name.value.trim())
            throw new Error("사용자 필드 이름을 입력하세요.");
          return { name: name.value.trim(), value: value.value };
        });
        const item = {
          id: itemId,
          category: form.get("category"),
          name,
          username: form.get("username"),
          secret: form.get("secret"),
          notes: form.get("notes"),
          fields,
        };
        const candidate = [...vaultItems];
        if (original) candidate[index] = item;
        else candidate.push(item);
        if (candidate.length > 500)
          throw new Error("보관함 항목은 최대 500개입니다.");
        await encryptVault(candidate);
        renderContent();
      },
    );
    for (const input of $("#modal").querySelectorAll(
      "input[name=name],input[name=username]",
    ))
      input.maxLength = 200;
    $("#modal [name=secret]").maxLength = 10000;
    for (const value of original?.fields || [])
      $("#vault-custom-fields").append(customRow(value));
    $("#add-vault-field").onclick = () => {
      if ($("#vault-custom-fields").children.length >= 20)
        return toast("필드는 최대 20개입니다.");
      $("#vault-custom-fields").append(customRow());
    };
    $("#generate-secret").onclick = () => {
      needKey();
      $("#modal [name=secret]").value = window.DIMVault.generateSecret();
    };
    $("#reveal-edit-secret").onclick = (event) => {
      needKey();
      const input = $("#modal [name=secret]");
      input.type = input.type === "password" ? "text" : "password";
      event.target.textContent =
        input.type === "password" ? "비밀값 표시" : "비밀값 숨김";
    };
  }
  function showSecret(index) {
    needKey();
    const item = vaultItems[index];
    if (!item) throw new Error("항목을 찾을 수 없습니다.");
    privateModal(
      "보관함 항목 보기",
      "<p>" +
        escapeHtml(item.name) +
        "</p>" +
        field(
          "비밀번호 / 토큰",
          "secret",
          item.secret || "",
          "password",
          false,
        ) +
        '<button type="button" id="reveal-vault-value">비밀값 표시</button>' +
        '<label class="field">보안 메모<textarea readonly>' +
        escapeHtml(item.notes || "") +
        "</textarea></label>" +
        (item.fields || [])
          .map((value) =>
            field(
              escapeHtml(value.name),
              "custom",
              value.value,
              "password",
              false,
            ),
          )
          .join(""),
      null,
    );
    for (const input of $("#modal").querySelectorAll("input"))
      input.readOnly = true;
    $("#reveal-vault-value").onclick = (event) => {
      needKey();
      const reveal = $("#modal [name=secret]").type === "password";
      for (const input of $("#modal").querySelectorAll("input"))
        input.type = reveal ? "text" : "password";
      event.target.textContent = reveal ? "비밀값 숨김" : "비밀값 표시";
    };
  }
  window.DIMCopySecret = async (index) => {
    needKey();
    const value = vaultItems[index]?.secret;
    if (typeof value !== "string") throw new Error("항목을 찾을 수 없습니다.");
    await navigator.clipboard.writeText(value);
    setTimeout(async () => {
      try {
        if ((await navigator.clipboard.readText()) === value)
          await navigator.clipboard.writeText("");
      } catch {
        /* Permission may be denied. */
      }
    }, 30000);
    toast(
      "복사했습니다. 30초 뒤 삭제를 시도하지만 브라우저·OS에서 보장되지 않습니다.",
    );
  };
  // Dynamic item actions resolve the current list, with no plaintext captured in closures.
  document.addEventListener("click", async (event) => {
    const action = event.target.closest("[data-action]")?.dataset.action;
    if (!action?.startsWith("remove-secret-")) return;
    try {
      needKey();
      const index = Number(action.slice(14)),
        item = vaultItems[index];
      if (!item) return;
      const generation = vaultGeneration;
      privateModal(
        "보관함 항목 삭제",
        "<p>이 항목을 삭제할까요? 연결된 페이지에는 끊어진 참조만 남습니다.</p>",
        async () => {
          needKey();
          if (generation !== vaultGeneration || vaultItems[index] !== item)
            throw new Error("보관함 상태가 변경되었습니다.");
          await encryptVault(vaultItems.filter((_, i) => i !== index));
          renderContent();
        },
        "삭제",
      );
    } catch (error) {
      toast(error.message);
    }
  });
  actions["new-secret"] = () => editSecret(null);
  actions["change-master"] = () => {
    needKey();
    const source = data.vault,
      generation = vaultGeneration;
    privateModal(
      "마스터 비밀번호 변경",
      field("현재 마스터 비밀번호", "current", "", "password") +
        field("새 마스터 비밀번호 (12~128자)", "master", "", "password") +
        field("새 비밀번호 확인", "confirmation", "", "password") +
        '<p class="quiet">기존 복구키는 계속 유효합니다.</p>',
      async (form) => {
        if (form.get("master") !== form.get("confirmation"))
          throw new Error("비밀번호가 일치하지 않습니다.");
        const result = await window.DIMVault.changeMasterPassword(
          source,
          form.get("current"),
          form.get("master"),
        );
        if (data.vault !== source)
          throw new Error("보관함이 변경되었습니다. 다시 시도하세요.");
        acceptVault(result, generation, source);
      },
    );
  };
  window.DIMVaultReferences = (page) =>
    '<h3>보관함 연결</h3><div class="vault-references">' +
    ((page.vaultRefs || [])
      .map((id) => {
        const index = vaultKey
          ? vaultItems.findIndex((item) => item.id === id)
          : -1;
        const item = index >= 0 ? vaultItems[index] : null;
        const action = "unlink-vault-" + id;
        actions[action] = () => {
          const current = data.pages.find((p) => p.id === selected);
          if (!current) return;
          current.vaultRefs = (current.vaultRefs || []).filter(
            (value) => value !== id,
          );
          changed();
          refreshReferences();
        };
        return (
          '<div class="vault-reference"><span>' +
          escapeHtml(
            !vaultKey
              ? "잠긴 보관함 참조"
              : item
                ? item.name
                : "사용할 수 없는 참조",
          ) +
          "</span>" +
          (item ? button("보기", "show-secret-" + index, "subtle") : "") +
          button("연결 해제", action, "text-button") +
          "</div>"
        );
      })
      .join("") || '<p class="quiet">연결된 항목이 없습니다.</p>') +
    button(
      vaultKey ? "항목 연결" : "보관함 잠금 해제",
      vaultKey ? "link-vault-item" : "unlock-vault",
      "subtle",
    ) +
    "</div>";
  actions["link-vault-item"] = async () => {
    const pageId = selected;
    await assignIds();
    const generation = vaultGeneration;
    privateModal(
      "보관함 항목 연결",
      '<p class="quiet">페이지에는 불투명 ID만 저장합니다.</p><label class="field">항목<select name="item">' +
        vaultItems
          .map(
            (item) =>
              '<option value="' +
              item.id +
              '">' +
              escapeHtml(item.name) +
              "</option>",
          )
          .join("") +
        "</select></label>",
      (form) => {
        needKey();
        if (generation !== vaultGeneration)
          throw new Error("보관함 상태가 변경되었습니다.");
        const page = data.pages.find((p) => p.id === pageId),
          id = form.get("item");
        if (!page || !vaultItems.some((item) => item.id === id))
          throw new Error("연결할 항목을 선택하세요.");
        page.vaultRefs = [...new Set([...(page.vaultRefs || []), id])];
        if (page.vaultRefs.length > 50) {
          page.vaultRefs = page.vaultRefs.slice(0, 50);
          throw new Error("연결은 최대 50개입니다.");
        }
        changed();
        refreshReferences();
      },
      "연결",
    );
  };
  // Reference actions may be used while the vault list has never been rendered.
  const renderReferences = window.DIMVaultReferences;
  window.DIMVaultReferences = (page) => {
    vaultItems.forEach((_, i) => {
      actions["show-secret-" + i] = () => showSecret(i);
    });
    return renderReferences(page);
  };

  window.DIMStickyDestroy = () => {
    dragging?.();
    dragging = null;
    stickyEditor?.destroy();
    stickyEditor = null;
    stickyPage = null;
    $("#sticky")?.remove();
  };
  window.DIMStickySync = (page) => {
    if (stickyPage !== page.id || !stickyEditor) return;
    stickyEditor.commands.setContent(page.content || page.body || "", {
      contentType: page.content ? "json" : "markdown",
      emitUpdate: false,
    });
  };
  window.DIMStickyBusy = (busy) => {
    stickyEditor?.setEditable(!busy, false);
    if ($("#sticky")) $("#sticky").inert = busy;
  };
  function bounds(el) {
    const width = Math.max(200, Math.min(el.offsetWidth, innerWidth - 16));
    const height = Math.max(180, Math.min(el.offsetHeight, innerHeight - 16));
    el.style.width = width + "px";
    el.style.height = height + "px";
    el.style.left =
      Math.max(
        8,
        Math.min(parseFloat(el.style.left) || 8, innerWidth - width - 8),
      ) + "px";
    el.style.top =
      Math.max(
        8,
        Math.min(parseFloat(el.style.top) || 8, innerHeight - height - 8),
      ) + "px";
  }
  window.DIMRenderSticky = () => {
    window.DIMStickyDestroy();
    const page = data.pages.find((p) => p.id === sticky);
    if (!page) return;
    const prefs = data.stickyView || {},
      el = document.createElement("aside");
    el.id = "sticky";
    el.setAttribute("aria-label", "페이지 포스트잇");
    el.dataset.color = Object.hasOwn(colors, prefs.color)
      ? prefs.color
      : "yellow";
    el.innerHTML =
      '<div class="sticky-header"><strong>' +
      escapeHtml(page.title) +
      "</strong>" +
      button("", "close-sticky", "icon-button", "close") +
      '</div><div class="sticky-tools"><button type="button" id="sticky-check">체크리스트</button><button type="button" id="sticky-layout">위치·크기</button><label>색상<select id="sticky-color">' +
      Object.entries(colors)
        .map(
          ([key, label]) =>
            '<option value="' +
            key +
            '" ' +
            (el.dataset.color === key ? "selected" : "") +
            ">" +
            label +
            "</option>",
        )
        .join("") +
      '</select></label><label><input id="sticky-restore" type="checkbox" ' +
      (prefs.restore === false ? "" : "checked") +
      '>다시 열기</label></div><div id="sticky-body"></div>';
    Object.assign(el.style, {
      left: (prefs.x ?? innerWidth - 326) + "px",
      top: (prefs.y ?? innerHeight - 420) + "px",
      right: "auto",
      bottom: "auto",
      width: (prefs.width || 320) + "px",
      height: (prefs.height || 360) + "px",
    });
    document.body.append(el);
    bounds(el);
    stickyPage = page.id;
    stickyEditor = window.createDIMEditor(
      $("#sticky-body"),
      page,
      (content, body) => {
        if (pageBusy) return;
        const current = data.pages.find((p) => p.id === stickyPage);
        if (!current) return;
        recordHistory(current);
        current.content = content;
        current.body = body;
        current.updated = today();
        changed();
        if (view === "pages" && selected === current.id && editor) {
          editor.commands.setContent(content, { emitUpdate: false });
          if ($("#checklist-links"))
            $("#checklist-links").innerHTML = checklistLinks(current);
        }
      },
      { slash: false },
    );
    stickyEditor.view.dom.setAttribute("aria-label", "포스트잇 본문");
    const remember = () => {
      if (!el.isConnected) return;
      bounds(el);
      const rect = el.getBoundingClientRect();
      data.stickyView = {
        page: page.id,
        x: rect.x,
        y: rect.y,
        width: rect.width,
        height: rect.height,
        color: el.dataset.color,
        restore: $("#sticky-restore", el).checked,
      };
      changed();
    };
    el.addEventListener("pointerup", remember);
    $("#sticky-layout").onclick = () => {
      const rect = el.getBoundingClientRect();
      modal(
        "포스트잇 위치·크기",
        '<p class="quiet">화면 안에서 위치와 크기를 조절합니다. 방향키로 숫자를 바꿀 수 있습니다.</p>' +
          field("가로 위치 (px)", "x", Math.round(rect.x), "number") +
          field("세로 위치 (px)", "y", Math.round(rect.y), "number") +
          field("너비 (px)", "width", Math.round(rect.width), "number") +
          field("높이 (px)", "height", Math.round(rect.height), "number"),
        (form) => {
          if (!el.isConnected)
            throw new Error(
              "포스트잇 표시 상태가 바뀌었습니다. 다시 열어주세요.",
            );
          const values = Object.fromEntries(
            ["x", "y", "width", "height"].map((key) => [
              key,
              Number(form.get(key)),
            ]),
          );
          if (
            !Object.values(values).every(Number.isInteger) ||
            values.width < 200 ||
            values.height < 180 ||
            values.width > innerWidth - 16 ||
            values.height > innerHeight - 16 ||
            values.x < 8 ||
            values.y < 8 ||
            values.x + values.width > innerWidth - 8 ||
            values.y + values.height > innerHeight - 8
          )
            throw new Error(
              "화면 안의 위치와 크기를 입력하세요. 최소 크기는 200×180px입니다.",
            );
          for (const key of ["width", "height"])
            el.style[key] = values[key] + "px";
          el.style.left = values.x + "px";
          el.style.top = values.y + "px";
          remember();
        },
      );
      for (const input of $("#modal").querySelectorAll("input[type=number]"))
        input.step = "1";
    };
    $("#sticky-color").onchange = (event) => {
      el.dataset.color = event.target.value;
      remember();
    };
    $("#sticky-restore").onchange = remember;
    $("#sticky-check").onclick = () =>
      stickyEditor.chain().focus().toggleTaskList().run();
    $(".sticky-header", el).onpointerdown = (event) => {
      if (event.target.closest("button") || event.button !== 0) return;
      event.preventDefault();
      const start = el.getBoundingClientRect(),
        x = event.clientX,
        y = event.clientY;
      const move = (event) => {
        el.style.left = start.x + event.clientX - x + "px";
        el.style.top = start.y + event.clientY - y + "px";
        bounds(el);
      };
      const finish = () => {
        document.removeEventListener("pointermove", move);
        document.removeEventListener("pointerup", finish);
        dragging = null;
        remember();
      };
      dragging = () => {
        document.removeEventListener("pointermove", move);
        document.removeEventListener("pointerup", finish);
      };
      document.addEventListener("pointermove", move);
      document.addEventListener("pointerup", finish);
    };
    window.DIMStickyBusy(pageBusy);
  };
  window.addEventListener("resize", () => {
    if ($("#sticky")) bounds($("#sticky"));
  });
  window.DIMPrivateReset = () => {
    window.DIMVaultClear();
    window.DIMStickyDestroy();
  };
})();
