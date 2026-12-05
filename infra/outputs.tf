output "ecr_repository_url" {
  value = aws_ecr_repository.app.repository_url
}

output "role_arn" {
  value = aws_iam_role.app.arn
}

# vira o configmap <servico>-infra no deploy
output "config" {
  value = merge(
    {
      SQS_FILA_ENTRADA = aws_sqs_queue.entrada.name
    },
    { for chave, nome in local.filas_destino : "SQS_FILA_${upper(chave)}" => nome },
    local.config_extra
  )
}
