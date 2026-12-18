(async function () {
  try {
    const env = JSON.parse(Native.settings());
    const result = await zeekrMain({
      platform: "Android", env,
      log(message) {
        const text = String(message).replace(/^\[极氪签到(?:·明细)?\]\s*/, "");
        if (/账号:|Token 来源:|Token 过期:/.test(text)) return;
        Native.line(text.replace(/\{.*\}/g, "（接口详情已隐藏）"));
      },
      async http(request) {
        const response = JSON.parse(Native.http(JSON.stringify(request)));
        if (!response) throw new Error("网络请求失败");
        return response;
      }
    });
    const r = result.result;
    if (result.authDead) return Native.done("认证失败，请更新 Token");
    if (!result.ok || !r) {
      const offline = result.lines.some(line => line.includes("网络请求失败"));
      return Native.done(offline ? "网络请求失败" : "执行失败，请核对账号或接口");
    }
    const partial = (r.failed || []).length || result.lines.some(line => line.includes("❌"));
    Native.done((partial ? "存在未完成项" : "成功") +
      " · 碎片 " + r.debrisCount + " · 能量 " + r.walkVal + " · 极值 " + r.integralVal);
  } catch (_) { Native.done("脚本执行异常"); }
})();
