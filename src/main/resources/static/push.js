"use strict";
(() => {
  let generation = 0;
  window.DIMPushReset = () => {
    generation++;
  };
  const guard = (owner, ticket) => {
    if (me?.id !== owner || generation !== ticket)
      throw Error("계정이 변경되었습니다. 다시 진행하세요.");
  };
  const decode = (value) => {
    const raw = atob(value.replace(/-/g, "+").replace(/_/g, "/"));
    return Uint8Array.from(raw, (c) => c.charCodeAt(0));
  };
  function supported() {
    return (
      "serviceWorker" in navigator &&
      "PushManager" in window &&
      "Notification" in window &&
      window.isSecureContext
    );
  }
  actions["connect-push"] = async () => {
    if (!me) return authModal(false);
    if (!supported())
      return toast(
        "이 브라우저는 웹 푸시를 지원하지 않습니다. 앱 내 알림은 계속 사용할 수 있습니다.",
      );
    const owner = me.id,
      ticket = generation,
      config = await request("/api/push/config");
    guard(owner, ticket);
    if (!config.configured)
      return toast(
        "웹 푸시 서버 설정 후 연결할 수 있습니다. 앱 내 알림은 유지됩니다.",
      );
    try {
      const permission = await Notification.requestPermission();
      guard(owner, ticket);
      if (permission !== "granted")
        return toast(
          "브라우저 알림 권한을 받지 못했습니다. 앱 내 알림은 유지됩니다.",
        );
      const registration = await navigator.serviceWorker.ready;
      let subscription = await registration.pushManager.getSubscription();
      if (!subscription)
        subscription = await registration.pushManager.subscribe({
          userVisibleOnly: true,
          applicationServerKey: decode(config.publicKey),
        });
      guard(owner, ticket);
      const value = subscription.toJSON();
      await request("/api/push/subscriptions", {
        method: "POST",
        body: JSON.stringify({ endpoint: value.endpoint, keys: value.keys }),
      });
      guard(owner, ticket);
      toast("브라우저 알림을 연결했습니다. 알림 내용은 앱에서 확인하세요.");
    } catch (error) {
      toast(
        "브라우저 알림 연결을 완료하지 못했습니다. 앱 내 알림은 유지됩니다.",
      );
    }
  };
  actions["disconnect-push"] = async () => {
    if (!me) return authModal(false);
    if (!supported()) return toast("앱 내 알림은 계속 사용할 수 있습니다.");
    const owner = me.id,
      ticket = generation,
      registration = await navigator.serviceWorker.ready,
      subscription = await registration.pushManager.getSubscription();
    if (!subscription) return toast("이 브라우저에 연결된 구독이 없습니다.");
    const hash = Array.from(
      new Uint8Array(
        await crypto.subtle.digest(
          "SHA-256",
          new TextEncoder().encode(subscription.endpoint),
        ),
      ),
      (b) => b.toString(16).padStart(2, "0"),
    ).join("");
    const records = await request("/api/push/subscriptions");
    guard(owner, ticket);
    for (const item of records)
      if (item.endpointHash === hash)
        await request("/api/push/subscriptions/" + item.id, {
          method: "DELETE",
        });
    guard(owner, ticket);
    await subscription.unsubscribe();
    toast("이 브라우저의 푸시 연결을 해제했습니다. 앱 내 알림은 유지됩니다.");
  };
})();
