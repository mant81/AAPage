"use strict";
(() => {
  const originalSettings = settingsView;
  let epoch = 0;
  window.DIMTransferReset = () => {
    epoch++;
    const form = $("#modal [data-transfer-form]");
    if (form) {
      for (const input of form.querySelectorAll("input,textarea"))
        input.value = "";
      form.replaceChildren();
      $("#modal").close();
    }
  };
  function dataModal(title, body, onSubmit, label) {
    let completed = false;
    modal(
      title,
      body,
      onSubmit
        ? async (formData) => {
            await onSubmit(formData, form);
            completed = true;
          }
        : null,
      label,
    );
    const form = $("#modal-form"),
      dialog = $("#modal");
    form.dataset.transferForm = "true";
    const clear = () => {
      if (dialog.open && form.isConnected) return;
      if (!completed && form.isConnected) epoch++;
      for (const input of form.querySelectorAll("input,textarea"))
        input.value = "";
      form.replaceChildren();
      dialog.removeEventListener("close", clear);
    };
    dialog.addEventListener("close", clear);
  }
  function checkOwner(ticket, owner) {
    if (ticket !== epoch || me?.id !== owner)
      throw new Error("계정이 변경되어 작업을 취소했습니다.");
  }
  function authenticated() {
    if (!me || authExpired) throw new Error("로그인이 필요합니다.");
  }
  async function transport(path, body, multipart = false, binary = false) {
    if (!csrf) csrf = await request("/api/csrf");
    const response = await appFetch(path, {
      method: "POST",
      headers: {
        [csrf.headerName]: csrf.token,
        ...(multipart ? {} : { "Content-Type": "application/json" }),
      },
      body: multipart ? body : JSON.stringify(body),
      signal: AbortSignal.timeout(60000),
    });
    if (!response.ok) {
      const value = await response.json().catch(() => ({}));
      const error = new Error(
        value.message ||
          (response.status === 413
            ? "백업 파일 크기 한도를 초과했습니다."
            : "요청을 처리하지 못했습니다. 다시 확인하세요."),
      );
      error.status = response.status;
      throw error;
    }
    return binary
      ? new Uint8Array(await response.arrayBuffer())
      : response.json();
  }
  function saveFile(name, bytes, type = "application/json") {
    const url = URL.createObjectURL(new Blob([bytes], { type }));
    const link = document.createElement("a");
    link.href = url;
    link.download = name;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
  const countText = (counts = {}) =>
    `스페이스 ${counts.spaces || 0} · 페이지 ${counts.pages || 0} · 업무 ${counts.tasks || 0} · 일정 ${counts.events || 0}`;
  function summary(value) {
    const groups = [value.pagesAndSpaces, value.tasks, value.events].filter(
      Boolean,
    );
    return `추가 ${groups.reduce((sum, x) => sum + x.created, 0)} · 교체 ${groups.reduce((sum, x) => sum + x.replaced, 0)} · 건너뜀 ${groups.reduce((sum, x) => sum + x.skipped, 0)}`;
  }
  const consentFields = () =>
    '<label class="check-line"><input type="checkbox" name="includeVault" id="backup-vault">보관함 포함에 별도로 동의합니다</label><div id="backup-passwords" hidden>' +
    field(
      "파일 암호화 비밀번호 (12~128자)",
      "backupPassword",
      "",
      "password",
      false,
    ) +
    field("파일 비밀번호 확인", "backupConfirmation", "", "password", false) +
    '<p class="quiet">백업 비밀번호는 서버에 보내지 않습니다. 복원 후 원래 보관함 마스터/복구키도 필요합니다.</p></div>';
  function localManifest(includeVault) {
    const fields = [
      "id",
      "space",
      "parent",
      "title",
      "body",
      "content",
      "tags",
      "favorite",
      "position",
      "schemaVersion",
      "vaultRefs",
    ];
    const result = {
      spaces: data.spaces.map(({ id, name, color, position }) => ({
        id,
        name,
        color,
        position,
      })),
      pages: data.pages.map((p) =>
        Object.fromEntries(
          fields
            .filter((field) => p[field] !== undefined)
            .map((field) => [field, p[field]]),
        ),
      ),
      tasks: data.tasks,
      events: data.events,
    };
    if (includeVault && data.vault) result.vault = data.vault;
    return {
      format: "DIMPage",
      version: 1,
      exportedAt: new Date().toISOString(),
      data: result,
    };
  }
  function exportForm(local = false) {
    if (!local) authenticated();
    const ticket = epoch,
      owner = me?.id;
    dataModal(
      local ? "미저장 변경 복구용 사본" : "내 데이터 내보내기",
      '<p class="quiet">' +
        (local
          ? "현재 화면의 미저장 내용을 JSON 사본으로 보관합니다."
          : "저장된 활성 데이터의 현재본을 내보냅니다. 휴지통·과거 버전·알림·회원 정보는 제외합니다.") +
        "</p>" +
        (local
          ? ""
          : '<label class="field">형식<select name="format"><option value="json">구조화 JSON</option><option value="bundle">JSON + Markdown ZIP 묶음</option></select></label>' +
            field("로그인 비밀번호 확인", "password", "", "password")) +
        consentFields(),
      async (form, activeExportForm) => {
        checkOwner(ticket, owner);
        const includeVault = form.get("includeVault") === "on",
          backupPassword = form.get("backupPassword");
        if (
          includeVault &&
          (backupPassword !== form.get("backupConfirmation") ||
            typeof backupPassword !== "string" ||
            backupPassword.length < 12 ||
            backupPassword.length > 128)
        )
          throw new Error("백업 비밀번호(12~128자)와 확인이 일치해야 합니다.");
        let bytes,
          mediaType = "application/json",
          extension = "json";
        if (local)
          bytes = new TextEncoder().encode(
            JSON.stringify(localManifest(includeVault)),
          );
        else {
          await flushChanges();
          checkOwner(ticket, owner);
          const prepared = await transport("/api/exports", {
            password: form.get("password"),
            format: form.get("format"),
            includeVault,
            consent: includeVault,
          });
          checkOwner(ticket, owner);
          bytes = await transport(
            "/api/exports/" + prepared.id + "/download",
            { token: prepared.token },
            false,
            true,
          );
          if (form.get("format") === "bundle") {
            mediaType = "application/zip";
            extension = "zip";
          }
        }
        if (includeVault) {
          const encrypted = await window.DIMBackup.encryptBackup(
            bytes,
            backupPassword,
            mediaType,
          );
          bytes.fill(0);
          bytes = new TextEncoder().encode(JSON.stringify(encrypted));
          extension = "dimpage.json";
          mediaType = "application/json";
        }
        if (
          ticket !== epoch ||
          me?.id !== owner ||
          !activeExportForm?.isConnected ||
          !$("#modal").open
        )
          throw new Error("내보내기가 취소되었거나 계정이 변경되었습니다.");
        saveFile(
          "DIMPage-" +
            (local ? "draft-" : "backup-") +
            today() +
            "." +
            extension,
          bytes,
          mediaType,
        );
        toast("내 데이터 사본을 저장했습니다.");
      },
      "내보내기",
    );
    $("#backup-vault").onchange = (event) => {
      $("#backup-passwords").hidden = !event.target.checked;
    };
  }
  actions.export = () => exportForm(false);
  actions["export-local-draft"] = () => exportForm(true);
  settingsView = () =>
    originalSettings()
      .replace(
        "페이지, 업무, 일정과 암호화된 보관함을 JSON으로 저장합니다.",
        "JSON 또는 Markdown 묶음 · 재인증 · 보관함 별도 동의/암호화",
      )
      .replace("JSON 내보내기", "백업 내보내기") +
    '<section class="card transfer-settings"><h2>데이터 복원</h2><p class="quiet">DIMPage JSON, Markdown ZIP 묶음, 암호화 백업을 미리 확인하고 복원합니다. 기본은 사본 추가입니다.</p>' +
    button("백업 가져오기", "import-backup", "primary") +
    button("최근 처리 결과", "transfer-history", "subtle") +
    "</section>";
  actions["transfer-history"] = async () => {
    authenticated();
    const ticket = epoch,
      owner = me.id;
    const values = await request("/api/data-transfers");
    checkOwner(ticket, owner);
    dataModal(
      "최근 데이터 처리 결과",
      '<p class="quiet">최근 7일의 최대 20건입니다. 실패한 복원은 전체 취소됩니다.</p>' +
        (values
          .map(
            (row) =>
              '<div class="transfer-history-row"><strong>' +
              escapeHtml(row.kind === "EXPORT" ? "내보내기" : "가져오기") +
              " · " +
              escapeHtml(row.state) +
              "</strong><small>" +
              new Date(row.created).toLocaleString("ko-KR") +
              "</small><p>" +
              escapeHtml(
                row.receipt.message ||
                  (row.receipt.pagesAndSpaces
                    ? summary(row.receipt)
                    : countText(row.receipt.counts)),
              ) +
              "</p></div>",
          )
          .join("") || "<p>처리 기록이 없습니다.</p>"),
      null,
    );
  };
  actions["import-backup"] = () => {
    authenticated();
    const ticket = epoch,
      owner = me.id;
    dataModal(
      "백업 가져오기",
      '<p class="quiet">일반 파일은 10 MiB, 암호화 파일은 15 MiB 이하입니다. 이 단계는 데이터를 복원하지 않습니다.</p><label class="field">백업 파일<input name="file" type="file" accept=".json,.zip" required></label>' +
        field(
          "암호화 파일 비밀번호 (암호화 파일만)",
          "backupPassword",
          "",
          "password",
          false,
        ),
      async () => {
        checkOwner(ticket, owner);
        const file = $("#modal [name=file]").files[0];
        if (!file || file.size > 15 * 1024 * 1024)
          throw new Error("파일은 15 MiB 이하로 선택하세요.");
        let bytes = new Uint8Array(await file.arrayBuffer());
        if (bytes[0] !== 80 || bytes[1] !== 75) {
          let value;
          try {
            value = JSON.parse(new TextDecoder().decode(bytes));
          } catch {
            throw new Error("JSON 백업 형식을 확인하세요.");
          }
          if (value.format === "DIMPageEncryptedBackup")
            bytes = (
              await window.DIMBackup.decryptBackup(
                value,
                $("#modal [name=backupPassword]").value,
              )
            ).bytes;
        }
        const upload = new FormData();
        upload.set("file", new Blob([bytes]), "backup");
        checkOwner(ticket, owner);
        const manifest = await transport("/api/imports/inspect", upload, true);
        if (ticket !== epoch || me?.id !== owner)
          throw new Error("계정이 변경되었습니다.");
        setTimeout(() => {
          if (ticket === epoch && me?.id === owner) importOptions(manifest);
        }, 0);
      },
      "파일 확인",
    );
  };
  function importOptions(manifest) {
    const source = manifest.data,
      ticket = epoch,
      owner = me?.id;
    const counts = Object.fromEntries(
      ["spaces", "pages", "tasks", "events"].map((key) => [
        key,
        source[key].length,
      ]),
    );
    const existing = {
      spaces: new Set(data.spaces.map((x) => x.id)),
      pages: new Set(data.pages.map((x) => x.id)),
      tasks: new Set(data.tasks.map((x) => x.id)),
      events: new Set(data.events.map((x) => x.id)),
    };
    const conflicts = Object.entries(existing).reduce(
      (sum, [key, ids]) =>
        sum + source[key].filter((x) => ids.has(x.id)).length,
      0,
    );
    const labels = {
      spaces: "스페이스",
      pages: "페이지",
      tasks: "업무",
      events: "일정",
    };
    const rows = Object.entries(existing).flatMap(([collection, ids]) =>
      source[collection]
        .filter((item) => ids.has(item.id))
        .map((item) => ({
          collection,
          id: item.id,
          title: item.title || item.name || item.id,
        })),
    );
    const choices = new Map(),
      selected = new Set(rows.map((_, i) => i));
    let conflictPage = 0;
    dataModal(
      "복원 내용 미리 확인",
      "<p>" +
        countText(counts) +
        " · 현재 ID 충돌 " +
        conflicts +
        '개</p><div class="transfer-preview-list" tabindex="0" role="region" aria-label="가져올 페이지 요약">' +
        source.pages
          .slice(0, 30)
          .map(
            (page) =>
              "<p>" + escapeHtml(page.title || "제목 없는 페이지") + "</p>",
          )
          .join("") +
        (source.pages.length > 30
          ? "<p>외 " + (source.pages.length - 30) + "개</p>"
          : "") +
        '</div><label class="field">충돌 처리<select name="mode"><option value="copy">사본으로 추가 (새 ID)</option><option value="skip">동일 ID 건너뛰기</option><option value="replace">동일 ID 교체</option></select></label>' +
        (rows.length
          ? '<section aria-label="충돌 항목 정책"><p>개별 설정이 없는 항목은 위의 기본 정책을 적용합니다. 혼합 정책의 관계가 맞지 않으면 전체 복원을 취소합니다.</p><label class="check-line"><input type="checkbox" id="import-select-all" checked>모든 충돌 선택</label><label class="field">선택 항목 일괄 정책<select id="import-batch-mode"><option value="copy">사본 추가</option><option value="skip">건너뛰기</option><option value="replace">교체</option><option value="">기본 정책 따르기</option></select></label><button type="button" class="subtle" id="apply-import-policy">선택 항목에 적용</button><p id="import-policy-status" role="status"></p><div id="import-conflict-rows" class="transfer-preview-list"></div><div><button type="button" class="subtle" id="import-conflict-prev">이전 충돌</button><span id="import-conflict-range"></span><button type="button" class="subtle" id="import-conflict-next">다음 충돌</button></div></section>'
          : "") +
        (source.vault
          ? '<label class="field">보관함<select name="vaultPolicy"><option value="keep">현재 보관함 유지</option><option value="replace">파일 보관함으로 교체</option></select></label><label class="check-line"><input type="checkbox" name="consent">기존 보관함 교체와 파일 마스터/복구키 필요에 별도로 동의합니다</label>'
          : '<p class="quiet">보관함이 없는 파일입니다. 가져오는 페이지의 보관함 참조는 제거합니다.</p>') +
        field("로그인 비밀번호 확인", "password", "", "password"),
      async (form) => {
        checkOwner(ticket, owner);
        await flushChanges();
        const result = await transport("/api/imports/preview", {
          manifest,
          decisions: Object.fromEntries(
            Object.keys(labels)
              .map((collection) => [
                collection,
                Object.fromEntries(
                  rows.flatMap((r, i) =>
                    r.collection === collection && choices.has(i)
                      ? [[r.id, choices.get(i)]]
                      : [],
                  ),
                ),
              ])
              .filter(([, values]) => Object.keys(values).length),
          ),
          mode: form.get("mode"),
          vaultPolicy: form.get("vaultPolicy") || "keep",
          consent: form.get("consent") === "on",
          password: form.get("password"),
        });
        if (ticket !== epoch || me?.id !== owner)
          throw new Error("계정이 변경되었습니다.");
        if (result.state !== "READY")
          throw new Error(
            result.message + " (전체 취소 · 최근 처리 결과에 기록)",
          );
        setTimeout(() => {
          if (ticket === epoch && me?.id === owner) confirmImport(result);
        }, 0);
      },
      "서버 검증/미리보기",
    );
    if (rows.length) {
      const draw = () => {
        const from = conflictPage * 100,
          to = Math.min(from + 100, rows.length);
        $("#import-conflict-rows").innerHTML = rows
          .slice(from, to)
          .map((r, offset) => {
            const index = from + offset,
              label = labels[r.collection] + " · " + r.title;
            return `<div class="history-row"><label><input type="checkbox" data-import-select="${index}" ${selected.has(index) ? "checked" : ""}>${escapeHtml(label)}</label><select aria-label="${escapeHtml(label)} 충돌 처리" data-import-choice="${index}">${[
              ["", "기본 정책"],
              ["copy", "사본 추가"],
              ["skip", "건너뛰기"],
              ["replace", "교체"],
            ]
              .map(
                ([value, text]) =>
                  `<option value="${value}" ${(choices.get(index) || "") === value ? "selected" : ""}>${text}</option>`,
              )
              .join("")}</select></div>`;
          })
          .join("");
        $("#import-conflict-range").textContent =
          ` ${from + 1}~${to} / ${rows.length} `;
        $("#import-conflict-prev").disabled = conflictPage === 0;
        $("#import-conflict-next").disabled = to === rows.length;
        $("#import-policy-status").textContent =
          `선택 ${selected.size}개 · 개별 정책 ${choices.size}개`;
        $("#import-select-all").checked = selected.size === rows.length;
        $("#import-select-all").indeterminate =
          selected.size > 0 && selected.size < rows.length;
      };
      $("#import-conflict-rows").onchange = (event) => {
        if (event.target.dataset.importChoice !== undefined) {
          const index = Number(event.target.dataset.importChoice);
          if (event.target.value) choices.set(index, event.target.value);
          else choices.delete(index);
        } else if (event.target.dataset.importSelect !== undefined) {
          const index = Number(event.target.dataset.importSelect);
          if (event.target.checked) selected.add(index);
          else selected.delete(index);
        }
        $("#import-policy-status").textContent =
          `선택 ${selected.size}개 · 개별 정책 ${choices.size}개`;
        $("#import-select-all").checked = selected.size === rows.length;
        $("#import-select-all").indeterminate =
          selected.size > 0 && selected.size < rows.length;
      };
      $("#import-select-all").onchange = (event) => {
        selected.clear();
        if (event.target.checked) rows.forEach((_, i) => selected.add(i));
        draw();
      };
      $("#apply-import-policy").onclick = () => {
        const mode = $("#import-batch-mode").value;
        for (const index of selected) {
          if (mode) choices.set(index, mode);
          else choices.delete(index);
        }
        draw();
      };
      $("#import-conflict-prev").onclick = () => {
        conflictPage--;
        draw();
      };
      $("#import-conflict-next").onclick = () => {
        conflictPage++;
        draw();
      };
      draw();
    }
  }
  function confirmImport(result) {
    const ticket = epoch,
      owner = me?.id;
    dataModal(
      "복원 적용 확인",
      "<p>" +
        summary(result) +
        '</p><p class="quiet">제거할 보관함 참조 ' +
        result.removedVaultRefs +
        "개 · 사용할 수 없는 페이지 링크 " +
        result.removedLinks +
        "개</p><p>아직 복원하지 않았습니다. 다른 창의 변경이 있거나 한 항목이라도 실패하면 전체 취소합니다. 미리보기는 5분간 유효합니다.</p>",
      async () => {
        checkOwner(ticket, owner);
        await flushChanges();
        setPageBusy(true);
        try {
          let receipt;
          try {
            receipt = await transport("/api/imports/" + result.id + "/commit", {
              token: result.token,
            });
          } catch (error) {
            if (error.status) throw error;
            // Same token is safe after a response loss; the server returns the original receipt.
            receipt = await transport("/api/imports/" + result.id + "/commit", {
              token: result.token,
            });
          }
          if (ticket !== epoch || me?.id !== owner)
            throw new Error("계정이 변경되었습니다.");
          lockVault();
          window.DIMStickyDestroy?.();
          sticky = null;
          await refreshWorkspace();
          shell();
          toast("복원 완료 · " + summary(receipt));
        } finally {
          setPageBusy(false);
        }
      },
      "복원 적용",
    );
  }
})();
