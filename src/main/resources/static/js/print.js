// Botão "Imprimir" da OS. Não usa onclick inline porque a Content-Security-Policy bloqueia scripts inline.
document.addEventListener('click', function (event) {
  if (event.target.closest('[data-print]')) {
    window.print();
  }
});
