package com.estoque.dto;

import jakarta.validation.constraints.Size;

public record FinalizarOrdemRequest(@Size(max = 500) String solucao) {
}
