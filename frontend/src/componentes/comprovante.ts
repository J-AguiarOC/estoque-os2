/**
 * Imprime o comprovante não fiscal pela impressão do navegador.
 * O HTML vem da API com o Basic (abrir a URL numa janela pediria login). Vai num iframe isolado:
 * sandbox sem allow-scripts (nenhum script roda nele); allow-same-origin para chamar print();
 * allow-modals porque a janela de impressão é um modal.
 *
 * A promessa termina assim que print() volta (no Chrome e no Edge, quando o operador fecha a janela
 * de impressão), sem depender do afterprint, que nem todo navegador envia. O foco nunca vai para o
 * comprovante: com ele lá, Esc, Enter e F4 não chegariam à tela de venda.
 */
const LIMITE_CARGA_MS = 10_000;
const LIMITE_REMOCAO_MS = 60_000;

export function imprimirHtml(html: string): Promise<void> {
  return new Promise((resolve) => {
    const iframe = document.createElement('iframe');
    iframe.setAttribute('sandbox', 'allow-same-origin allow-modals');
    iframe.setAttribute('aria-hidden', 'true');
    iframe.setAttribute('tabindex', '-1');
    iframe.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0;';

    let removido = false;
    const remover = () => {
      if (removido) return;
      removido = true;
      iframe.remove();
    };

    // HTML que não carrega não pode prender a tela em "Abrindo impressão…"
    const desistir = setTimeout(() => {
      remover();
      resolve();
    }, LIMITE_CARGA_MS);

    iframe.onload = () => {
      clearTimeout(desistir);
      const janela = iframe.contentWindow;
      if (!janela) {
        remover();
        resolve();
        return;
      }
      // Sai da página depois da impressão; num navegador em que print() não espera, o iframe
      // precisa continuar aqui até o fim da impressão, então a remoção não é imediata.
      janela.addEventListener('afterprint', remover);
      setTimeout(remover, LIMITE_REMOCAO_MS);
      try {
        janela.print();
      } finally {
        if (document.activeElement === iframe) iframe.blur();
        resolve();
      }
    };
    iframe.srcdoc = html;
    document.body.appendChild(iframe);
  });
}
