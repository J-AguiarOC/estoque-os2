/**
 * Imprime o comprovante não fiscal pela impressão do navegador.
 * O HTML vem da API com o Basic (abrir a URL numa janela pediria login). Vai num iframe isolado:
 * sandbox sem allow-scripts (nenhum script roda nele); allow-same-origin para chamar print();
 * allow-modals porque a janela de impressão é um modal.
 */
export function imprimirHtml(html: string): Promise<void> {
  return new Promise((resolve) => {
    const iframe = document.createElement('iframe');
    iframe.setAttribute('sandbox', 'allow-same-origin allow-modals');
    iframe.setAttribute('aria-hidden', 'true');
    iframe.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0;';
    let removido = false;
    const remover = () => {
      if (removido) return;
      removido = true;
      iframe.remove();
      resolve();
    };
    iframe.onload = () => {
      const janela = iframe.contentWindow;
      if (!janela) return remover();
      janela.addEventListener('afterprint', remover);
      janela.focus();
      janela.print();
      setTimeout(remover, 60_000); // navegador que não avisa o fim da impressão
    };
    iframe.srcdoc = html;
    document.body.appendChild(iframe);
  });
}
