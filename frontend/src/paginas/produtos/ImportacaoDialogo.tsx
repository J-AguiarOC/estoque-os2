import { useState } from 'react';
import { importarProdutos } from '../../api/produtos';
import type { ImportacaoProdutos } from '../../api/tipos';
import { Campo } from '../../componentes/Campo';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useEnvio } from '../../hooks/useEnvio';
import { formatarDinheiro, paraCentavos } from '../../util/dinheiro';
import { formatarQuantidade, paraMilesimos } from '../../util/quantidade';
import { MODELO_CSV, podeImportar, problemaDoArquivo, resumo } from './importacao';

interface Props {
  aoImportar: (quantidade: number) => void;
  aoFechar: () => void;
}

function baixarModelo() {
  const url = URL.createObjectURL(new Blob([MODELO_CSV], { type: 'text/csv;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = 'modelo-produtos.csv';
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 0);
}

/**
 * Carga de produtos novos por planilha CSV: primeiro confere (nada é gravado), depois importa.
 * É tudo ou nada; SKU já cadastrado é erro (alteração é pela tela do produto).
 */
export function ImportacaoDialogo({ aoImportar, aoFechar }: Props) {
  const [arquivo, setArquivo] = useState<File | null>(null);
  const [problema, setProblema] = useState<string | null>(null);
  const [resultado, setResultado] = useState<ImportacaoProdutos | null>(null);
  const envio = useEnvio();

  function escolher(f: File | null) {
    setArquivo(f);
    setResultado(null);
    envio.setErro(null);
    setProblema(f ? problemaDoArquivo(f) : null);
  }

  async function enviar(simular: boolean) {
    if (!arquivo || problema) return;
    const r = await envio.executar(() => importarProdutos(arquivo, simular));
    if (!r) return;
    if (!simular && r.importados > 0) {
      aoImportar(r.importados);
      return;
    }
    setResultado(r);
  }

  return (
    <Dialogo titulo="Importar produtos" aoFechar={aoFechar} largura={760}>
      <div className="pilha">
        <p className="suave">
          Planilha CSV com uma linha por produto novo. Obrigatórios: <strong>sku</strong>, <strong>nome</strong> e{' '}
          <strong>preco_venda</strong>. O estoque inicial entra como entrada no histórico. Se alguma linha tiver erro,
          nenhuma é importada.{' '}
          <button type="button" className="secundario" onClick={baixarModelo}>
            Baixar modelo
          </button>
        </p>
        <p className="suave">
          No Excel, formate a coluna <strong>codigo_barras</strong> como Texto antes de digitar (senão os zeros à
          esquerda somem) e salve como CSV.
        </p>
        <Campo
          rotulo="Arquivo CSV"
          type="file"
          accept=".csv,.txt,text/csv"
          onChange={(e) => escolher(e.target.files?.[0] ?? null)}
          erro={problema ?? undefined}
        />
        <MensagemErro erro={envio.erro} />

        {resultado && (
          <>
            <p className={`mensagem ${resultado.totalErros > 0 ? 'erro' : 'sucesso'}`} role="status">
              {resumo(resultado)}
            </p>
            {resultado.colunasIgnoradas.length > 0 && (
              <p className="suave">Colunas ignoradas: {resultado.colunasIgnoradas.join(', ')}.</p>
            )}
            {resultado.erros.length > 0 && (
              <div className="tabela">
                <table>
                  <thead>
                    <tr>
                      <th className="num">Linha</th>
                      <th>Problema</th>
                    </tr>
                  </thead>
                  <tbody>
                    {resultado.erros.map((e) => (
                      <tr key={e.linha}>
                        <td className="num">{e.linha}</td>
                        <td>{e.mensagem}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                {resultado.totalErros > resultado.erros.length && (
                  <p className="suave">Mostrando {resultado.erros.length} de {resultado.totalErros} linhas com erro.</p>
                )}
              </div>
            )}
            {resultado.totalErros === 0 && resultado.previa.length > 0 && (
              <div className="tabela">
                <table>
                  <thead>
                    <tr>
                      <th>SKU</th>
                      <th>Nome</th>
                      <th>Código de barras</th>
                      <th className="num">Preço</th>
                      <th className="num">Estoque inicial</th>
                    </tr>
                  </thead>
                  <tbody>
                    {resultado.previa.map((p) => (
                      <tr key={p.linha}>
                        <td className="mono">{p.sku}</td>
                        <td>{p.nome}</td>
                        <td className="mono">{p.codigoBarras}</td>
                        <td className="num">{formatarDinheiro(paraCentavos(p.precoVenda))}</td>
                        <td className="num">{formatarQuantidade(paraMilesimos(p.estoqueInicial), p.unidade)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                {resultado.validas > resultado.previa.length && (
                  <p className="suave">Mostrando os {resultado.previa.length} primeiros de {resultado.validas}.</p>
                )}
              </div>
            )}
          </>
        )}

        <div className="acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button
            type="button"
            className={podeImportar(resultado) ? 'secundario' : undefined}
            disabled={!arquivo || !!problema || envio.enviando}
            onClick={() => void enviar(true)}
          >
            {envio.enviando ? 'Enviando…' : 'Conferir'}
          </button>
          {podeImportar(resultado) && (
            <button type="button" disabled={envio.enviando} onClick={() => void enviar(false)}>
              Importar {resultado!.validas.toLocaleString('pt-BR')} produtos
            </button>
          )}
        </div>
      </div>
    </Dialogo>
  );
}
