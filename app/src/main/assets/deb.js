// Adapts the PC's page to the app: the page already uses the launcher's look, so this only
// hides what the app has itself (task bar, menu) and tightens the margins.
(function () {
  if (window.debStyled) return;
  window.debStyled = true;

  var css = document.createElement('style');
  css.textContent = [
    '#app{padding:8px 12px 24px!important}',
    '#taskbar{display:none!important}',
    'html,body{overflow-x:hidden}'
  ].join('');
  document.head.appendChild(css);

  // The page's own home is replaced by the app's list.
  var openScreen = window.open_;
  window.open_ = function (name) {
    if (name === 'home') Deb.close();
    else openScreen(name);
  };
  var back = document.querySelector('#top button');
  if (back) back.textContent = '‹ Back';

  // The app's own browser has no speech recognition, so Android listens instead.
  window.talk = function () {
    post('/cmd', { text: 'quiet' });
    Deb.listen();
  };
})();
