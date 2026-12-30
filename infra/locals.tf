locals {
  common_tags = {
    environment = var.environment
    squad       = "grupo-52"
    sigla       = "g52"
    project     = "tech-challenge"
    service     = var.service
  }

  nome = "g52-${var.service}-${var.environment}"

  # filas sempre g52-<nome>-<env>, todas criadas pelo g52-infra-sqs-tech-challenge; aqui só os nomes
  fila_entrada  = "g52-execution-commands-${var.environment}"
  filas_destino = {
    os = "g52-os-saga-replies-${var.environment}"
  }
}
