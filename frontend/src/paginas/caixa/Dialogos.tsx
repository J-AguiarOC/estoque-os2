import { useState, type FormEvent } from 'react';
import { fecharCaixa, movimentarCaixa, type TipoMovimentoCaixa } from '../../api/caixas';
import type { Caixa } from '../../api/tipos';
import { Campo, errosDaApi } from '../../componentes/Campo';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useEnvio } from '../../hooks/useEnvio';
import { lerDinheiro } from '../../util/dinheiro';
import { FORMAS } from '../venda/pagamento';
import { CONTAGEM_VAZIA, montarFechamento, type Contagem } from './fechamento';

interface MovimentoProps {
  caixa: Caixa;
  tipo: TipoMovimentoCaixa;
  aoConcluir: (caixa: Caixa) => void;
  aoFechar: () => void;
}

/** Sangria (retirada de dinheiro da gaveta) ou suprimento (reforço de troco), sempre com motivo. */
export function MovimentoCaixaDialogo({ caixa, tipo, aoConcluir, aoFechar }: MovimentoProps) {
  const [valor, setValor] = useState('');
  const [motivo, setMotivo] = useState('');
  const [erros, setErros] = useState<{ valor?: string; motivo?: string }>({});
  const envio = useEnvio();
  const api = errosDaApi(envio.erro);

  async function enviar(e: FormEvent) {
    e.preventDefault();
    const centavos = lerDinheiro(valor);
    const novos = {
      ...((centavos === null || centavos === 0) && { valor: 'Valor em reais maior que zero' }),
      ...(!motivo.trim() && { motivo: 'Informe o motivo' }),
    };
    setErros(novos);
    if (centavos === null || Object.keys(novos).length > 0) return;
    const atualizado = await envio.executar(() => movimentarCaixa(caixa.id, tipo, centavos, motivo.trim()));
    if (atualizado) aoConcluir(atualizado);
  }

  const sangria = tipo === 'sangria';
  return (
    <Dialogo titulo={sangria ? 'Sangria' : 'Suprimento'} aoFechar={aoFechar}>
      <form className="pilha" onSubmit={enviar} noValidate>
        <p className="suave">
          {sangria ? 'Retirada de dinheiro da gaveta (ex.: depósito no cofre).' : 'Reforço de troco colocado na gaveta.'}
        </p>
        <Campo rotulo="Valor (R$)" value={valor} onChange={(e) => setValor(e.target.value)} erro={erros.valor ?? api.valor} inputMode="decimal" placeholder="0,00" />
        <Campo rotulo="Motivo" value={motivo} onChange={(e) => setMotivo(e.target.value)} erro={erros.motivo ?? api.motivo} maxLength={255} />
        <MensagemErro erro={envio.erro} listarCampos={false} />
        <div className="acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button type="submit" disabled={envio.enviando}>
            {envio.enviando ? 'Registrando…' : `Registrar ${sangria ? 'sangria' : 'suprimento'}`}
          </button>
        </div>
      </form>
    </Dialogo>
  );
}

interface FechamentoProps {
  caixa: Caixa;
  aoFechado: (caixa: Caixa) => void;
  aoFechar: () => void;
}

/**
 * Fechamento cego: o operador informa o que contou, por forma, sem ver antes quanto deveria haver.
 * O esperado e a diferença aparecem só depois de fechar.
 */
export function FechamentoDialogo({ caixa, aoFechado, aoFechar }: FechamentoProps) {
  const [contagem, setContagem] = useState<Contagem>(CONTAGEM_VAZIA);
  const [observacao, setObservacao] = useState('');
  const [erros, setErros] = useState<Record<string, string | undefined>>({});
  const envio = useEnvio();

  async function enviar(e: FormEvent) {
    e.preventDefault();
    const { req, erros: novos } = montarFechamento(contagem, observacao);
    setErros(novos);
    if (!req) return;
    const fechado = await envio.executar(() => fecharCaixa(caixa.id, req));
    if (fechado) aoFechado(fechado);
  }

  return (
    <Dialogo titulo={`Fechar o caixa ${caixa.id}`} aoFechar={aoFechar}>
      <form className="pilha" onSubmit={enviar} noValidate>
        <p className="suave">
          Conte o dinheiro da gaveta (com o fundo de troco) e some os comprovantes de PIX e cartão. Deixe em branco o que
          não houve. Se o extrato de PIX ou cartão ficou negativo por um estorno, digite com o sinal (ex.: -50,00). A
          conferência com o esperado aparece depois de fechar.
        </p>
        <div className="form-grade">
          {FORMAS.map(({ forma, nome }) => (
            <Campo
              key={forma}
              rotulo={`${nome} (R$)`}
              value={contagem[forma]}
              onChange={(e) => setContagem((c) => ({ ...c, [forma]: e.target.value }))}
              erro={erros[forma]}
              // teclado decimal do celular não tem "-": só o dinheiro não aceita negativo
              inputMode={forma === 'DINHEIRO' ? 'decimal' : 'text'}
              placeholder="0,00"
            />
          ))}
        </div>
        <Campo rotulo="Observação" value={observacao} onChange={(e) => setObservacao(e.target.value)} erro={erros.observacao} dica="Opcional." maxLength={255} />
        <MensagemErro erro={envio.erro} />
        <div className="acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button type="submit" disabled={envio.enviando}>
            {envio.enviando ? 'Fechando…' : 'Fechar caixa'}
          </button>
        </div>
      </form>
    </Dialogo>
  );
}
