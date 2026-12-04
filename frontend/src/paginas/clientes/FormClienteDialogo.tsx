import { useState, type FormEvent } from 'react';
import { atualizarCliente, criarCliente } from '../../api/clientes';
import type { Cliente, ClienteRequest } from '../../api/tipos';
import { Campo, errosDaApi } from '../../componentes/Campo';
import { Dialogo } from '../../componentes/Dialogo';
import { MensagemErro } from '../../componentes/MensagemErro';
import { useEnvio } from '../../hooks/useEnvio';
import { documentoMascarado } from '../../util/documento';
import { formDeCliente, validarCliente } from './formCliente';

interface Props {
  cliente?: Cliente;
  aoSalvar: (cliente: Cliente) => void;
  aoFechar: () => void;
}

/** LGPD: só o nome é obrigatório; peça o resto apenas se o cliente quiser informar. */
export function FormClienteDialogo({ cliente, aoSalvar, aoFechar }: Props) {
  const [form, setForm] = useState<ClienteRequest>(() => formDeCliente(cliente));
  const [erros, setErros] = useState<Partial<Record<keyof ClienteRequest, string>>>({});
  // documento mascarado: quem não é ADMIN não vê nem troca o CPF/CNPJ já cadastrado (LGPD)
  const documentoFixo = documentoMascarado(formDeCliente(cliente).documento);
  const envio = useEnvio();
  const api = errosDaApi(envio.erro);
  const erro = (campo: keyof ClienteRequest) => erros[campo] ?? api[campo];
  const mudar = (campo: keyof ClienteRequest) => (e: { target: { value: string } }) => {
    setForm((f) => ({ ...f, [campo]: e.target.value }));
    setErros(({ [campo]: _, ...resto }) => resto);
  };

  async function salvar(e: FormEvent) {
    e.preventDefault();
    const { req, erros: novos } = validarCliente(form);
    setErros(novos);
    if (!req) return;
    const salvo = await envio.executar(() => (cliente ? atualizarCliente(cliente.id, req) : criarCliente(req)));
    if (salvo) aoSalvar(salvo);
  }

  return (
    <Dialogo titulo={cliente ? 'Editar cliente' : 'Novo cliente'} aoFechar={aoFechar}>
      <form className="pilha" onSubmit={salvar} noValidate>
        <Campo rotulo="Nome" value={form.nome} onChange={mudar('nome')} erro={erro('nome')} maxLength={120} />
        <Campo
          rotulo="CPF ou CNPJ"
          value={form.documento}
          onChange={mudar('documento')}
          erro={erro('documento')}
          dica={documentoFixo ? 'Só o ADMIN altera o CPF/CNPJ.' : 'Opcional.'}
          readOnly={documentoFixo}
          maxLength={20}
          autoComplete="off"
        />
        <Campo rotulo="Telefone" value={form.telefone} onChange={mudar('telefone')} erro={erro('telefone')} dica="Opcional." inputMode="tel" maxLength={20} />
        <Campo rotulo="E-mail" value={form.email} onChange={mudar('email')} erro={erro('email')} dica="Opcional." type="email" maxLength={120} />
        <MensagemErro erro={envio.erro} listarCampos={false} />
        <div className="acoes fim">
          <button type="button" className="secundario" onClick={aoFechar}>
            Cancelar
          </button>
          <button type="submit" disabled={envio.enviando}>
            {envio.enviando ? 'Salvando…' : 'Salvar'}
          </button>
        </div>
      </form>
    </Dialogo>
  );
}
