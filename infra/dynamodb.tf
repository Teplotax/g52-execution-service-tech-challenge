# catálogo, estoque e reservas; gsi1 por tipo de peça ou insumo, gsi2 por modelo
resource "aws_dynamodb_table" "catalogo" {
  name         = "g52-execution-catalogo-${var.environment}"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "pk"
  range_key    = "sk"

  attribute {
    name = "pk"
    type = "S"
  }
  attribute {
    name = "sk"
    type = "S"
  }
  attribute {
    name = "gsi1pk"
    type = "S"
  }
  attribute {
    name = "gsi1sk"
    type = "S"
  }
  attribute {
    name = "gsi2pk"
    type = "S"
  }
  attribute {
    name = "gsi2sk"
    type = "S"
  }

  global_secondary_index {
    name            = "gsi1"
    hash_key        = "gsi1pk"
    range_key       = "gsi1sk"
    projection_type = "ALL"
  }

  global_secondary_index {
    name            = "gsi2"
    hash_key        = "gsi2pk"
    range_key       = "gsi2sk"
    projection_type = "ALL"
  }

  point_in_time_recovery {
    enabled = false
  }
}

# diagnóstico, itens, reservas e andamento; gsi1 por status vira a fila de execução
resource "aws_dynamodb_table" "execucoes" {
  name         = "g52-execution-execucoes-${var.environment}"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "pk"
  range_key    = "sk"

  attribute {
    name = "pk"
    type = "S"
  }
  attribute {
    name = "sk"
    type = "S"
  }
  attribute {
    name = "gsi1pk"
    type = "S"
  }
  attribute {
    name = "gsi1sk"
    type = "S"
  }

  global_secondary_index {
    name            = "gsi1"
    hash_key        = "gsi1pk"
    range_key       = "gsi1sk"
    projection_type = "ALL"
  }
}

# outbox e mensagens processadas; gsi1 só tem as pendentes de envio
resource "aws_dynamodb_table" "mensagens" {
  name         = "g52-execution-mensagens-${var.environment}"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "pk"

  attribute {
    name = "pk"
    type = "S"
  }
  attribute {
    name = "gsi1pk"
    type = "S"
  }
  attribute {
    name = "gsi1sk"
    type = "S"
  }

  global_secondary_index {
    name            = "gsi1"
    hash_key        = "gsi1pk"
    range_key       = "gsi1sk"
    projection_type = "ALL"
  }

  ttl {
    attribute_name = "expiraEm"
    enabled        = true
  }
}

data "aws_iam_policy_document" "dynamodb" {
  statement {
    sid = "TabelasDoServico"
    actions = [
      "dynamodb:GetItem",
      "dynamodb:BatchGetItem",
      "dynamodb:Query",
      "dynamodb:Scan",
      "dynamodb:PutItem",
      "dynamodb:UpdateItem",
      "dynamodb:DeleteItem",
      "dynamodb:BatchWriteItem",
      "dynamodb:ConditionCheckItem",
      "dynamodb:DescribeTable",
    ]
    resources = flatten([
      for t in [aws_dynamodb_table.catalogo, aws_dynamodb_table.execucoes, aws_dynamodb_table.mensagens] : [t.arn, "${t.arn}/index/*"]
    ])
  }
}

locals {
  politicas_extras = [data.aws_iam_policy_document.dynamodb.json]
  config_extra = {
    DYNAMODB_TABELA_CATALOGO  = aws_dynamodb_table.catalogo.name
    DYNAMODB_TABELA_EXECUCOES = aws_dynamodb_table.execucoes.name
    DYNAMODB_TABELA_MENSAGENS = aws_dynamodb_table.mensagens.name
  }
}
