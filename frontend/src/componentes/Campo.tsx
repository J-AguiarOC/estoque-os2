import { useId, type InputHTMLAttributes, type ReactNode } from 'react';
import { ErroApi } from '../api/cliente';

interface Props extends Omit<InputHTMLAttributes<HTMLInputElement>, 'id'> {
  rotulo: ReactNode;
  /** mensagem do campo (validação da tela ou erros.<campo> da API) */
  erro?: string | undefined;
  dica?: ReactNode;
  /** ocupa a linha inteira num .form-grade */
  largo?: boolean;
}

/** Rótulo + campo + mensagem de erro ligada ao campo (leitor de tela anuncia). */
export function Campo({ rotulo, erro, dica, largo, ...input }: Props) {
  const id = useId();
  const idMensagem = `${id}-msg`;
  return (
    <label htmlFor={id} className={largo ? 'campo largo' : 'campo'}>
      {rotulo}
      <input id={id} aria-invalid={erro ? true : undefined} aria-describedby={erro || dica ? idMensagem : undefined} {...input} />
      {(erro || dica) && (
        <small id={idMensagem} className={erro ? 'erro-campo' : 'suave'}>
          {erro ?? dica}
        </small>
      )}
    </label>
  );
}

/** Erros por campo do 400 da API ({@code erros.<campo>}), para juntar aos da validação da tela. */
export function errosDaApi(erro: unknown): Record<string, string> {
  return erro instanceof ErroApi ? erro.erros : {};
}
