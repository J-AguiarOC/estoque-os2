import { useState, type FormEvent } from 'react';
import { BUSCA_MINIMA_CLIENTE, listarClientes } from '../../api/clientes';
import { atualizarOrdem, criarOrdem } from '../../api/ordens';
import { buscarProdutos } from '../../api/produtos';
import type { Cliente, OrdemServico, Produto } from '../../api/tipos';
import { useUsuario } from '../../auth/AuthContext';
import { pode } from '../../auth/permissoes';
import { Campo, errosDaApi } from '../../componentes/Campo';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useAtraso } from '../../hooks/useAtraso';
import { useConsulta } from '../../hooks/useConsulta';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDinheiro, lerDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarDocumento } from '../../util/documento';
import { lerQuantidade, subtotal } from '../../util/quantidade';
import { FormClienteDialogo } from '../clientes/FormClienteDialogo';
import {
  adicionarProduto,
  errosDaApiNaOrdem,
  formDeOrdem,
  totalDaPrevia,
  validarOrdem,
  type FormOrdem,
  type ItemForm,
} from './ordem';

interface Props {
  /** sem OS: nova */
  os?: OrdemServico;
  aoSalvar: (os: OrdemServico) => void;
  aoFechar: () => void;
}

/** Abrir ou editar OS. Preço da peça editável só para o ADMIN (a API recusa os demais). */
export function FormOrdemDialogo({ os, aoSalvar, aoFechar }: Props) {
  const usuario = useUsuario();
  const editaPreco = pode(usuario.perfil, 'alterarPreco');
  const [form, setForm] = useState<FormOrdem>(() => formDeOrdem(os));
  const [erros, setErros] = useState<Record<string, string>>({});
  const envio = useEnvio();
  const api = errosDaApiNaOrdem(errosDaApi(envio.erro), form);
  const erro = (campo: string) => erros[campo] ?? api[campo];

  const mudar = (campo: 'cliente' | 'descricaoProblema' | 'maoDeObra') => (e: { target: { value: string } }) => {
    setForm((f) => ({ ...f, [campo]: e.target.value }));
    setErros(({ [campo]: _, ...resto }) => resto);
  };
  const mudarItem = (produtoId: number, campo: 'quantidade' | 'preco', valor: string) => {
    setForm((f) => ({ ...f, itens: f.itens.map((i) => (i.produtoId === produtoId ? { ...i, [campo]: valor } : i)) }));
    setErros(({ [`${campo}.${produtoId}`]: _, ...resto }) => resto);
  };

  async function salvar(e: FormEvent) {
    e.preventDefault();
    const { req, erros: novos } = validarOrdem(form);
    setErros(novos);
    if (!req) return;
    const salva = await envio.executar(() => (os ? atualizarOrdem(os.id, req) : criarOrdem(req)));
    if (salva) aoSalvar(salva);
  }

  return (
    <Dialogo titulo={os ? `Editar OS nº ${os.id}` : 'Nova ordem de serviço'} aoFechar={aoFechar} largura={880}>
      <form className="pilha" onSubmit={salvar} noValidate>
        <EscolherCliente
          form={form}
          erro={erro('cliente')}
          aoMudarTexto={mudar('cliente')}
          aoEscolher={(c) => {
            setForm((f) => ({ ...f, clienteId: c?.id ?? null, clienteNome: c?.nome ?? '', cliente: c ? '' : f.cliente }));
            setErros(({ cliente: _, ...resto }) => resto);
          }}
        />

        <label className="campo largo">
          Problema relatado
          <textarea
            rows={2}
            maxLength={500}
            value={form.descricaoProblema}
            onChange={mudar('descricaoProblema')}
            aria-invalid={erro('descricaoProblema') ? true : undefined}
          />
          {erro('descricaoProblema') && <small className="erro-campo">{erro('descricaoProblema')}</small>}
        </label>

        <fieldset className="pilha">
          <legend>Peças</legend>
          <BuscarPeca aoEscolher={(p) => setForm((f) => adicionarProduto(f, p))} />
          {form.itens.length === 0 && <p className="suave">Nenhuma peça. A OS pode ter só mão de obra.</p>}
          {form.itens.length > 0 && (
            <div className="tabela">
              <table>
                <thead>
                  <tr>
                    <th>Peça</th>
                    <th className="num">Quantidade</th>
                    <th className="num">Preço</th>
                    <th className="num">Subtotal</th>
                    <th aria-label="Remover" />
                  </tr>
                </thead>
                <tbody>
                  {form.itens.map((i) => (
                    <LinhaItem
                      key={i.produtoId}
                      item={i}
                      editaPreco={editaPreco}
                      erroQtd={erro(`quantidade.${i.produtoId}`)}
                      erroPreco={erro(`preco.${i.produtoId}`)}
                      aoMudar={mudarItem}
                      aoRemover={() => setForm((f) => ({ ...f, itens: f.itens.filter((x) => x.produtoId !== i.produtoId) }))}
                    />
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {erro('itens') && <p className="erro-campo">{erro('itens')}</p>}
          {!editaPreco && form.itens.length > 0 && (
            <p className="suave dica">O preço das peças é o do cadastro. Só o administrador altera.</p>
          )}
        </fieldset>

        <div className="form-grade">
          <Campo rotulo="Mão de obra (R$)" value={form.maoDeObra} onChange={mudar('maoDeObra')} erro={erro('maoDeObra')} inputMode="decimal" placeholder="0,00" />
          <p className="total-previa">
            Total previsto <strong>{formatarDinheiro(totalDaPrevia(form))}</strong>
          </p>
        </div>

        <MensagemErro erro={envio.erro} listarCampos={false} />
        <div className="acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button type="submit" disabled={envio.enviando}>
            {envio.enviando ? 'Salvando…' : os ? 'Salvar' : 'Abrir OS'}
          </button>
        </div>
      </form>
    </Dialogo>
  );
}

interface LinhaProps {
  item: ItemForm;
  editaPreco: boolean;
  erroQtd: string | undefined;
  erroPreco: string | undefined;
  aoMudar: (produtoId: number, campo: 'quantidade' | 'preco', valor: string) => void;
  aoRemover: () => void;
}

function LinhaItem({ item: i, editaPreco, erroQtd, erroPreco, aoMudar, aoRemover }: LinhaProps) {
  const q = lerQuantidade(i.quantidade, i.unidade);
  const p = lerDinheiro(i.preco);
  const precoMudou = p !== null && p !== i.precoBase;
  return (
    <tr>
      <td>
        <span className="mono">{i.sku}</span> {i.nome}
      </td>
      <td className="num">
        <input
          className="campo-edicao qtd"
          aria-label={`Quantidade de ${i.sku} (${i.unidade})`}
          aria-invalid={erroQtd ? true : undefined}
          inputMode="decimal"
          value={i.quantidade}
          onChange={(e) => aoMudar(i.produtoId, 'quantidade', e.target.value)}
        />{' '}
        {i.unidade}
        {erroQtd && <small className="erro-campo bloco">{erroQtd}</small>}
      </td>
      <td className="num">
        {editaPreco ? (
          <input
            className={`campo-edicao preco${precoMudou ? ' alterado' : ''}`}
            aria-label={`Preço de ${i.sku}`}
            aria-invalid={erroPreco ? true : undefined}
            inputMode="decimal"
            value={i.preco}
            onChange={(e) => aoMudar(i.produtoId, 'preco', e.target.value)}
          />
        ) : (
          p !== null && formatarDinheiro(p)
        )}
        {erroPreco && <small className="erro-campo bloco">{erroPreco}</small>}
      </td>
      <td className="num">{q !== null && p !== null ? formatarDinheiro(subtotal(p, q)) : '—'}</td>
      <td className="acoes-linha">
        <button type="button" className="remover" aria-label={`Remover ${i.sku}`} onClick={aoRemover}>
          ×
        </button>
      </td>
    </tr>
  );
}

interface ClienteProps {
  form: FormOrdem;
  erro: string | undefined;
  aoMudarTexto: (e: { target: { value: string } }) => void;
  aoEscolher: (c: Cliente | null) => void;
}

/** Cliente do cadastro (busca por nome ou CPF/CNPJ, com cadastro rápido) ou só o nome, avulso. */
function EscolherCliente({ form, erro, aoMudarTexto, aoEscolher }: ClienteProps) {
  const [busca, setBusca] = useState('');
  const termo = useAtraso(busca.trim());
  const [cadastrando, setCadastrando] = useState(false);
  const consulta = useConsulta(
    () => (termo.length >= BUSCA_MINIMA_CLIENTE ? listarClientes(termo, false, 0, 6) : Promise.resolve(null)),
    termo,
  );

  if (form.clienteId !== null) {
    return (
      <div className="campo largo">
        Cliente
        <p className="cliente-escolhido">
          <strong>{form.clienteNome}</strong>{' '}
          <span className="suave">(do cadastro)</span>{' '}
          <button type="button" className="secundario" onClick={() => aoEscolher(null)}>
            Trocar
          </button>
        </p>
      </div>
    );
  }

  const encontrados = consulta.dados?.content ?? [];
  return (
    <div className="pilha">
      <div className="form-grade">
        <label className="campo">
          Buscar no cadastro
          <input
            type="search"
            placeholder="Nome ou CPF/CNPJ"
            value={busca}
            onChange={(e) => setBusca(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault();
                if (encontrados.length === 1) aoEscolher(encontrados[0]!);
              }
            }}
          />
        </label>
        <Campo rotulo="ou nome do cliente (avulso)" value={form.cliente} onChange={aoMudarTexto} erro={erro} maxLength={150} />
      </div>
      {termo.length >= BUSCA_MINIMA_CLIENTE && consulta.dados && (
        <ul className="lista-escolha" aria-label="Clientes encontrados">
          {encontrados.map((c) => (
            <li key={c.id}>
              <button type="button" className="secundario" onClick={() => aoEscolher(c)}>
                {c.nome}
                {c.documento && <span className="suave"> · {formatarDocumento(c.documento)}</span>}
                {c.telefone && <span className="suave"> · {c.telefone}</span>}
              </button>
            </li>
          ))}
          {encontrados.length === 0 && <li className="suave">Nenhum cliente com “{termo}”.</li>}
          <li>
            <button type="button" className="secundario" onClick={() => setCadastrando(true)}>
              + Cadastrar cliente
            </button>
          </li>
        </ul>
      )}
      {cadastrando && (
        <FormClienteDialogo
          aoFechar={() => setCadastrando(false)}
          aoSalvar={(c) => {
            setCadastrando(false);
            aoEscolher(c);
          }}
        />
      )}
    </div>
  );
}

/** Busca de peça por nome, SKU ou código de barras; Enter com um resultado só já inclui. */
function BuscarPeca({ aoEscolher }: { aoEscolher: (p: Produto) => void }) {
  const [busca, setBusca] = useState('');
  const termo = useAtraso(busca.trim());
  const consulta = useConsulta(() => (termo ? buscarProdutos(termo, 8) : Promise.resolve(null)), termo);
  const encontrados = termo ? (consulta.dados?.content ?? []) : [];

  function escolher(p: Produto) {
    aoEscolher(p);
    setBusca('');
  }

  return (
    <div className="pilha">
      <label className="campo">
        Adicionar peça
        <input
          type="search"
          placeholder="Nome, SKU ou código de barras"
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
      {termo && consulta.dados && (
        <ul className="lista-escolha" aria-label="Peças encontradas">
          {encontrados.map((p) => (
            <li key={p.id}>
              <button type="button" className="secundario" onClick={() => escolher(p)}>
                <span className="mono">{p.sku}</span> {p.nome} · {formatarDinheiro(paraCentavos(p.precoVenda))}
                <span className="suave"> · estoque {p.quantidadeEstoque} {p.unidade}</span>
              </button>
            </li>
          ))}
          {encontrados.length === 0 && <li className="suave">Nenhuma peça com “{termo}”.</li>}
        </ul>
      )}
    </div>
  );
}
