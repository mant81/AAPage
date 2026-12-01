"use strict";
(() => {
  let generation = 0;
  const guard = (ticket) => {
    if (ticket !== generation || document.hidden)
      throw Error("인증 화면이 변경되었습니다. 다시 진행하세요.");
  };
  function clear() {
    const form = $("#modal [data-member-mfa]");
    if (!form) return;
    for (const input of form.querySelectorAll("input,textarea")) {
      input.value = "";
      input.removeAttribute("value");
    }
    form.replaceChildren();
    $("#modal").close();
  }
  window.DIMMemberMfaReset = () => {
    generation++;
    clear();
  };
  function ownModal(title, body, submit, label = "확인") {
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
    form.dataset.memberMfa = "true";
    const cleanup = () => {
      if (dialog.open && form.isConnected) return;
      if (!completed && form.isConnected) generation++;
      for (const input of form.querySelectorAll("input,textarea")) {
        input.value = "";
        input.removeAttribute("value");
      }
      form.onsubmit = null;
      form.replaceChildren();
      dialog.removeEventListener("close", cleanup);
    };
    dialog.addEventListener("close", cleanup);
    for (const input of form.querySelectorAll("[name=password]")) {
      input.minLength = 12;
      input.maxLength = 128;
      input.autocomplete = "current-password";
    }
    const code = form.querySelector("[name=code]");
    if (code) {
      code.pattern = "[0-9]{6}";
      code.inputMode = "numeric";
      code.minLength = code.maxLength = 6;
    }
  }
  function codes(values) {
    ownModal(
      "회원 MFA 복구 코드",
      '<p>한 번만 표시합니다. 안전한 곳에 보관하세요. 창을 닫거나 탭을 숨기면 지웁니다. 모든 기기가 로그아웃되었습니다. 다시 로그인하세요.</p><label class="field">일회용 복구 코드<textarea id="member-recovery-codes" readonly rows="10">' +
        escapeHtml(values.join("\n")) +
        "</textarea></label>",
      () => {},
      "보관했습니다",
    );
  }
  function completeWithCodes(result) {
    endLocalSession();
    const ticket = generation;
    setTimeout(() => {
      if (ticket === generation && !document.hidden && !me)
        codes(result.recoveryCodes);
    }, 0);
  }
  const factorFields = () =>
    '<label class="field">인증 방법<select name="method" id="member-mfa-method"><option value="code">인증앱 번호</option><option value="recovery">복구 코드</option></select></label><div id="member-code-field">' +
    field("인증앱 6자리 번호", "code") +
    '</div><div id="member-recovery-field" hidden>' +
    field("일회용 복구 코드", "recovery", "", "password", false) +
    "</div>";
  function bindFactor() {
    const select = $("#member-mfa-method");
    if (!select) return;
    select.onchange = () => {
      const recovery = select.value === "recovery";
      $("#member-code-field").hidden = recovery;
      $("#member-recovery-field").hidden = !recovery;
      $("#modal [name=code]").required = !recovery;
      $("#modal [name=recovery]").required = recovery;
    };
  }
  const factorData = (form) => ({
    [form.get("method") === "recovery" ? "recovery" : "code"]: form.get(
      form.get("method") === "recovery" ? "recovery" : "code",
    ),
  });
  window.DIMMemberMfaChallenge = () => {
    const ticket = generation;
    ownModal(
      "로그인 2단계 인증",
      "<p>인증앱 번호 또는 미사용 복구 코드로 로그인을 완료하세요. 이미 사용한 인증앱 번호는 다음 번호로 바뀔 때까지 다시 사용할 수 없습니다.</p>" +
        factorFields() +
        button("인증 취소 및 로그아웃", "cancel-member-mfa", "subtle"),
      async (form) => {
        guard(ticket);
        await request("/api/mfa/challenge", {
          method: "POST",
          body: JSON.stringify(factorData(form)),
        });
        guard(ticket);
        csrf = null;
        await loadAccount();
        shell();
        toast("2단계 인증을 완료했습니다.");
      },
      "로그인 완료",
    );
    bindFactor();
  };
  actions["cancel-member-mfa"] = async () => {
    await request("/api/logout", { method: "POST" });
    endLocalSession();
  };
  actions["member-mfa"] = async () => {
    if (!me) return authModal(false);
    const ticket = generation,
      state = await request("/api/mfa");
    guard(ticket);
    ownModal(
      "로그인 2단계 인증 관리",
      "<p>현재 상태: " +
        (state.enabled ? "사용 중" : "미사용") +
        "</p><p>활성화·해제·복구 코드 변경 후에는 모든 기기가 로그아웃됩니다. 비밀번호 재설정은 MFA를 해제하지 않습니다.</p>" +
        (state.enabled
          ? "<p>남은 복구 코드: " +
            state.recoveryRemaining +
            "개</p>" +
            button("복구 코드 재발급", "renew-member-codes", "subtle") +
            button("2단계 인증 해제", "disable-member-mfa", "subtle")
          : state.keyConfigured
            ? button("인증앱 등록", "enroll-member-mfa", "primary") +
              (state.pending
                ? button(
                    "등록 확인 계속",
                    "confirm-pending-member-mfa",
                    "subtle",
                  )
                : "")
            : "<p>MFA 암호화 키 설정 후 등록할 수 있습니다.</p>"),
      null,
    );
  };
  actions["enroll-member-mfa"] = () => {
    const ticket = generation;
    ownModal(
      "회원 인증앱 등록",
      field("현재 로그인 비밀번호", "password", "", "password"),
      async (form) => {
        guard(ticket);
        const setup = await request("/api/mfa/enroll", {
          method: "POST",
          body: JSON.stringify({ password: form.get("password") }),
        });
        guard(ticket);
        setTimeout(() => {
          if (ticket !== generation || document.hidden) return;
          ownModal(
            "회원 인증앱 확인",
            '<p>인증앱에 등록한 뒤 5분 안에 번호를 입력하세요.</p><div id="member-mfa-qr"></div>' +
              field("인증앱 등록 키", "seed", setup.secret) +
              field("인증앱 6자리 번호", "code"),
            async (confirmation) => {
              guard(ticket);
              const result = await request("/api/mfa/confirm", {
                method: "POST",
                body: JSON.stringify({ code: confirmation.get("code") }),
              });
              guard(ticket);
              completeWithCodes(result);
            },
            "MFA 활성화",
          );
          $("#modal [name=seed]").readOnly = true;
          const form = $("#modal-form");
          window
            .DIMAdminQR(setup.uri)
            .then((data) => {
              if (
                form.isConnected &&
                ticket === generation &&
                !document.hidden
              ) {
                const image = document.createElement("img");
                image.src = data;
                image.alt = "DIMPage 회원 인증앱 등록 QR";
                $("#member-mfa-qr").replaceChildren(image);
              }
            })
            .catch(() => {
              if (form.isConnected)
                $("#member-mfa-qr").textContent = "등록 키를 직접 입력하세요.";
            });
          setup.secret = "";
          setup.uri = "";
        }, 0);
      },
    );
  };

  actions["confirm-pending-member-mfa"] = () => {
    const ticket = generation;
    ownModal(
      "회원 인증앱 확인",
      field("인증앱 6자리 번호", "code"),
      async (form) => {
        guard(ticket);
        const result = await request("/api/mfa/confirm", {
          method: "POST",
          body: JSON.stringify({ code: form.get("code") }),
        });
        guard(ticket);
        completeWithCodes(result);
      },
      "MFA 활성화",
    );
  };
  actions["disable-member-mfa"] = () => {
    const ticket = generation;
    ownModal(
      "회원 MFA 해제",
      field("현재 로그인 비밀번호", "password", "", "password") +
        factorFields(),
      async (form) => {
        guard(ticket);
        await request("/api/mfa/disable", {
          method: "POST",
          body: JSON.stringify({
            password: form.get("password"),
            ...factorData(form),
          }),
        });
        guard(ticket);
        endLocalSession();
        toast("MFA를 해제했습니다. 다시 로그인하세요.");
      },
      "해제",
    );
    bindFactor();
  };
  actions["renew-member-codes"] = () => {
    const ticket = generation;
    ownModal(
      "회원 복구 코드 재발급",
      field("현재 로그인 비밀번호", "password", "", "password") +
        field("사용하지 않은 인증앱 6자리 번호", "code") +
        "<p>기존 복구 코드는 모두 폐기합니다.</p>",
      async (form) => {
        guard(ticket);
        const result = await request("/api/mfa/recovery-codes", {
          method: "POST",
          body: JSON.stringify({
            password: form.get("password"),
            code: form.get("code"),
          }),
        });
        guard(ticket);
        completeWithCodes(result);
      },
      "재발급",
    );
  };
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) {
      generation++;
      clear();
    }
  });
})();
