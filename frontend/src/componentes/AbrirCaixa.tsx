import { useState, type FormEvent } from 'react';
import { abrirCaixa } from '../api/caixas';
import { ErroApi } from '../api/cliente';
import type { Caixa } from '../api/tipos';
import { lerDinheiro } from '../util/dinheiro';
import { MensagemErro } from './MensagemErro';

/** Sem caixa aberto não se vende: abre com o fundo de troco (o dinheiro que já está na gaveta). */
export function AbrirCaixa({ aoAbrir }: { aoAbrir: (caixa: Caixa) => void }) {
  const [fundo, setFundo] = useState('');
  const [erro, setErro] = useState<unknown>(null);
  const [enviando, setEnviando] = useState(false);

  async function enviar(e: FormEvent) {
    e.preventDefault();
    const centavos = lerDinheiro(fundo.trim() === '' ? '0' : fundo);
    if (centavos === null) {
      setErro(new ErroApi(400, 'Informe o fundo de troco em reais, por exemplo 100,00.'));
      return;
    }
    setErro(null);
    setEnviando(true);
    try {
      aoAbrir(await abrirCaixa(centavos));
    } catch (falha) {
      setErro(falha);
    } finally {
      setEnviando(false);
    }
  }

  return (
    <form className="cartao abrir-caixa" onSubmit={enviar}>
      <h2>Nenhum caixa aberto</h2>
      <p className="suave">Para vender, abra o seu caixa informando o fundo de troco que está na gaveta.</p>
      <label>
        Fundo de troco (R$)
        <input value={fundo} onChange={(e) => setFundo(e.target.value)} inputMode="decimal" autoFocus placeholder="0,00" />
      </label>
      <MensagemErro erro={erro} />
      <button type="submit" disabled={enviando}>
        {enviando ? 'Abrindo…' : 'Abrir caixa'}
      </button>
    </form>
  );
}
