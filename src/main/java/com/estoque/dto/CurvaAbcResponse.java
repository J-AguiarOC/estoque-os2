package com.estoque.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CurvaAbcResponse(LocalDate inicio, LocalDate fim, BigDecimal total, List<CurvaAbcItem> itens) {
}
