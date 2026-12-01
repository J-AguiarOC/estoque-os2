import { ErroApi } from '../api/cliente';

/** Mostra o texto que a API mandou (detail do RFC 7807) e, no 400, os erros por campo. */
export function MensagemErro({ erro }: { erro: unknown }) {
  if (!erro) return null;
  const mensagem = erro instanceof ErroApi ? erro.message : 'Erro inesperado. Tente de novo.';
  const campos = erro instanceof ErroApi ? Object.entries(erro.erros) : [];
  return (
    <div className="mensagem erro" role="alert">
      <p>{mensagem}</p>
      {campos.length > 0 && (
        <ul>
          {campos.map(([campo, texto]) => (
            <li key={campo}>
              <strong>{campo}</strong>: {texto}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
