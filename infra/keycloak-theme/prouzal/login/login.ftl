<!doctype html>
<html lang="fa" dir="rtl">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>ورود به مدرسه هوشمند پروزال</title>
  <link rel="stylesheet" href="${url.resourcesPath}/css/login.css">
</head>
<body>
  <main class="login-layout">
    <section class="welcome" aria-label="مدرسه هوشمند پروزال">
      <div class="brand"><span class="brand-mark">پ</span><span><strong>پروزال</strong><small>مدرسه هوشمند مجازی</small></span></div>
      <div class="welcome-content">
        <span class="badge">✦ یک دنیای تازه برای یادگیری</span>
        <h1>یادگیری،<br><span>یک ماجراجویی شیرین!</span></h1>
        <p>با هم یاد می‌گیریم، بازی می‌کنیم و هر روز یک قدم به آرزوهایمان نزدیک‌تر می‌شویم.</p>
        <div class="illustration" aria-hidden="true"><span class="star star-one">✦</span><span class="star star-two">★</span><div class="chalkboard"><span>سلام، دوست من!</span><strong>آماده یادگیری هستی؟</strong><div>✏️ &nbsp; 📚 &nbsp; 🎨</div></div><span class="mascot">🎓</span></div>
      </div>
      <p class="welcome-footer">فضایی برای رشد دانش‌آموزان و همراهی خانواده‌ها ♡</p>
    </section>
    <section class="form-side">
      <div class="login-card">
        <span class="card-icon" aria-hidden="true">👋</span>
        <p class="eyebrow">خوش اومدی به پروزال</p>
        <h2>وارد حساب خودت شو</h2>
        <p class="intro">برای ادامه، نام کاربری و رمز عبورت را وارد کن.</p>
        <#if message?has_content && message.type == 'error'>
          <div class="error-message" role="alert">${kcSanitize(message.summary)?no_esc}</div>
        </#if>
        <form id="kc-form-login" action="${url.loginAction}" method="post">
          <label for="username">نام کاربری</label>
          <input id="username" name="username" type="text" value="${(login.username!'')}" autocomplete="username" autofocus required placeholder="نام کاربری خودت را بنویس">
          <label for="password">رمز عبور</label>
          <input id="password" name="password" type="password" autocomplete="current-password" required placeholder="رمز عبور خودت را بنویس">
          <#if realm.rememberMe && !usernameHidden??><label class="remember"><input id="rememberMe" name="rememberMe" type="checkbox" <#if login.rememberMe??>checked</#if>> مرا به خاطر بسپار</label></#if>
          <input type="hidden" name="credentialId" value="${(auth.selectedCredential!'')}">
          <button type="submit">ورود به مدرسه <span aria-hidden="true">←</span></button>
        </form>
        <#if realm.resetPasswordAllowed><a class="forgot" href="${url.loginResetCredentialsUrl}">رمز عبورت را فراموش کردی؟</a></#if>
        <div class="card-note">🔒 اطلاعات ورود شما محفوظ می‌ماند.</div>
      </div>
      <p class="form-footer">با عشق برای یادگیری بهتر ساخته شده است ✨</p>
    </section>
  </main>
</body>
</html>
