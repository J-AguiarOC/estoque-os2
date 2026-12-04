import { useState } from 'react';
import { BUSCA_MINIMA_CLIENTE, listarClientes } from '../../api/clientes';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useAtraso } from '../../hooks/useAtraso';
import { useConsulta } from '../../hooks/useConsulta';
import { formatarDocumento } from '../../util/documento';
import { FormClienteDialogo } from '../clientes/FormClienteDialogo';
import type { ClienteDaVenda } from './carrinho';

interface Props {
  cliente: ClienteDaVenda | null;
  aoAbrir: () => void;
  aoRemover: () => void;
}

/** Linha do cliente da venda (opcional, escopo 4.2): sai no comprovante e no histórico. */
export function ClienteVenda({ cliente, aoAbrir, aoRemover }: Props) {
  return (
    <div className="cliente-venda">
      {cliente ? (
        <>
          <span>
            Cliente: <strong>{cliente.nome}</strong>
          </span>
          <button type="button" className="secundario" onClick={aoAbrir}>
            Trocar <kbd>F9</kbd>
          </button>
          <button type="button" className="secundario" onClick={aoRemover}>
            Remover
          </button>
        </>
      ) : (
        <button type="button" className="secundario" onClick={aoAbrir}>
          Identificar cliente <kbd>F9</kbd>
        </button>
      )}
    </div>
  );
}

interface DialogoProps {
  podeCadastrar: boolean;
  aoEscolher: (cliente: ClienteDaVenda) => void;
  aoFechar: () => void;
}

/** Busca no cadastro (nome ou CPF/CNPJ completo) com cadastro rápido. Enter escolhe quando só um aparece. */
export function EscolherClienteVenda({ podeCadastrar, aoEscolher, aoFechar }: DialogoProps) {
  const [busca, setBusca] = useState('');
  const termo = useAtraso(busca.trim());
  const [cadastrando, setCadastrando] = useState(false);
  const curta = termo.length < BUSCA_MINIMA_CLIENTE;
  const consulta = useConsulta(
    () => (curta ? Promise.resolve(null) : listarClientes(termo, false, 0, 8)),
    termo,
  );
  const encontrados = consulta.dados?.content ?? [];
  const escolher = (c: { id: number; nome: string }) => aoEscolher({ id: c.id, nome: c.nome });

  if (cadastrando) {
    return <FormClienteDialogo aoFechar={() => setCadastrando(false)} aoSalvar={escolher} />;
  }
  return (
    <Dialogo titulo="Cliente da venda" aoFechar={aoFechar}>
      <div className="pilha">
        <label className="campo">
          Nome ou CPF/CNPJ completo
          <input
            type="search"
            value={busca}
            onChange={(e) => setBusca(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault();
                if (encontrados.length === 1) escolher(encontrados[0]!);
              }
            }}
          />
        </label>
        {curta && <p className="suave">Digite ao menos {BUSCA_MINIMA_CLIENTE} letras.</p>}
        <MensagemErro erro={consulta.erro} />
        {!curta && consulta.dados && (
          <ul className="lista-escolha" aria-label="Clientes encontrados">
            {encontrados.map((c) => (
              <li key={c.id}>
                <button type="button" className="secundario" onClick={() => escolher(c)}>
                  {c.nome}
                  {c.documento && <span className="suave"> · {formatarDocumento(c.documento)}</span>}
                </button>
              </li>
            ))}
            {encontrados.length === 0 && <li className="suave">Nenhum cliente com “{termo}”.</li>}
          </ul>
        )}
        <div className="acoes fim">
          {podeCadastrar && (
            <button type="button" className="secundario" onClick={() => setCadastrando(true)}>
              Cadastrar cliente
            </button>
          )}
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
        </div>
      </div>
    </Dialogo>
  );
}
