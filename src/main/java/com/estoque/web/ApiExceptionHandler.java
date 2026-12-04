package com.estoque.web;

import com.estoque.exception.BusinessException;
import com.estoque.exception.CampoInvalidoException;
import com.estoque.exception.ConflictException;
import com.estoque.exception.EstoqueInsuficienteException;
import com.estoque.exception.NotFoundException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Todos os erros saem como RFC 7807 (application/problem+json). */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    ProblemDetail negocio(BusinessException ex) {
        return problema(HttpStatus.UNPROCESSABLE_ENTITY, "Regra de negócio violada", ex.getMessage());
    }

    /** Como o 422 comum, mais a lista "faltas" (produtoId, sku, nome, unidade, disponivel, necessario). */
    @ExceptionHandler(EstoqueInsuficienteException.class)
    ProblemDetail estoqueInsuficiente(EstoqueInsuficienteException ex) {
        ProblemDetail pd = negocio(ex);
        pd.setProperty("faltas", ex.getFaltas());
        return pd;
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail naoEncontrado(NotFoundException ex) {
        return problema(HttpStatus.NOT_FOUND, "Não encontrado", ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail conflito(ConflictException ex) {
        return problema(HttpStatus.CONFLICT, "Conflito", ex.getMessage());
    }

    /** Trava otimista (@Version) ou timeout de lock: o cliente pode simplesmente tentar de novo. */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ProblemDetail concorrencia(ConcurrencyFailureException ex) {
        return problema(HttpStatus.CONFLICT, "Conflito de concorrência",
                "O registro foi alterado por outra operação. Tente novamente.");
    }

    /**
     * Mensagem por restrição (AUDITORIA #19): o nome da restrição é procurado no texto do banco, que no
     * PostgreSQL vem como {@code "uk_clientes_documento"} e no H2 como {@code PUBLIC.UK_CLIENTES_DOCUMENTO_...}.
     * Em geral é uma corrida que passou pela checagem do serviço. O texto do banco (que traz o valor gravado)
     * nunca vai para a resposta.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integridade(DataIntegrityViolationException ex) {
        String banco = String.valueOf(ex.getMostSpecificCause().getMessage()).toLowerCase(Locale.ROOT);
        String detalhe = RESTRICOES.entrySet().stream()
                .filter(e -> banco.contains(e.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse("A operação viola uma restrição de dados (registro duplicado ou em uso).");
        return problema(HttpStatus.CONFLICT, "Violação de integridade", detalhe);
    }

    /** Restrições que um uso normal pode atingir (corrida entre dois pedidos), com a mensagem de cada uma. */
    private static final Map<String, String> RESTRICOES = Map.ofEntries(
            Map.entry("uk_clientes_documento", "Já existe um cliente com este CPF/CNPJ"),
            Map.entry("uk_produtos_sku", "Já existe um produto com este SKU"),
            Map.entry("uk_produtos_codigo_barras", "Já existe um produto com este código de barras"),
            Map.entry("uk_usuarios_login", "Já existe um usuário com este login"),
            Map.entry("uk_caixas_operador_aberto", "Este operador já tem um caixa aberto"),
            Map.entry("uk_item_os_produto", "O produto já está na OS: altere a quantidade do item"),
            Map.entry("uk_vendas_chave", "Esta venda já está sendo registrada (mesma Idempotency-Key): consulte antes de repetir"),
            Map.entry("fk_item_produto", "O produto está em uso em uma OS"),
            Map.entry("fk_itens_venda_produto", "O produto está em uso em uma venda"),
            Map.entry("fk_mov_produto", "O produto está em uso no histórico de estoque"));

    @ExceptionHandler(CampoInvalidoException.class)
    ProblemDetail campoInvalido(CampoInvalidoException ex) {
        ProblemDetail pd = problema(HttpStatus.BAD_REQUEST, "Dados inválidos", "Corrija os campos informados");
        pd.setProperty("erros", Map.of(ex.getCampo(), ex.getMessage()));
        return pd;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> erros = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(e -> erros.putIfAbsent(e.getField(), e.getDefaultMessage()));
        ProblemDetail pd = problema(HttpStatus.BAD_REQUEST, "Dados inválidos", "Corrija os campos informados");
        pd.setProperty("erros", erros);
        return handleExceptionInternal(ex, pd, headers, status, request);
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detalhe);
        pd.setTitle(titulo);
        return pd;
    }
}
