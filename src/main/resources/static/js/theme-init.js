// Aplica o tema (claro/escuro) antes da primeira pintura, evitando o "flash" de tema errado.
// Fica em arquivo próprio (e não inline) para que a Content-Security-Policy possa proibir scripts inline.
(function () {
  try {
    var t = localStorage.getItem('torque-theme');
    if (!t) t = window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
    document.documentElement.setAttribute('data-theme', t);
  } catch (e) { document.documentElement.setAttribute('data-theme', 'light'); }
})();
