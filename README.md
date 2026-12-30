# g52-execution-service-tech-challenge

Execution Service do Tech Challenge (Grupo 52), um dos três microsserviços da Fase 4. Dono do catálogo de serviços, peças e insumos, do estoque e das reservas, do diagnóstico e da fila de execução.

A arquitetura completa, a saga e o contrato das mensagens estão em [`g52-app-tech-challenge/docs/arquitetura`](https://github.com/Teplotax/g52-app-tech-challenge/tree/main/docs/arquitetura).

## Visão geral

| Item | Detalhe |
|---|---|
| Aplicação | Java 21 e Spring Boot 4, em `app/` |
| Banco | DynamoDB on-demand, com as tabelas `g52-execution-catalogo`, `g52-execution-execucoes` e `g52-execution-mensagens`, criadas pelo Terraform deste repositório. |
| Fila de entrada | `g52-execution-commands-<ambiente>`, com DLQ e `maxReceiveCount` 5, criada pelo `g52-infra-sqs-tech-challenge` |
| Envia para | `g52-os-saga-replies` |
| Kubernetes | Namespace `execution` no cluster `eks-tech-challenge-<ambiente>`, exposto pelo ALB compartilhado (`group.order` 20) |
| Rotas no ALB | `/servicos`, `/pecas`, `/insumos`, `/estoque`, `/execucoes` e `/aquisicao`, além de `/execution/info` |

## Rotas

Todas exigem o JWT da Lambda de autenticação com role `ADMIN`, menos `/aquisicao`, que é o link enviado ao setor de compras e vale pelo token HMAC.

| Rota | Uso |
|---|---|
| `POST, GET /servicos` (filtro `nome`), `GET, PUT, DELETE /servicos/{id}` | Serviços, com horas técnicas, tipos de peça e insumos |
| `POST, GET /pecas` (filtros `tipoPeca`, `nome`, `modeloId` e `ano`), `GET, PUT, DELETE /pecas/{sku}` | Peças |
| `POST, GET /insumos` (filtros `tipoInsumo`, `nome`, `modeloId` e `ano`), `GET, PUT, DELETE /insumos/{sku}` | Insumos, com embalagem e unidade de medida |
| `POST /pecas/{sku}/aplicacoes`, `DELETE /pecas/{sku}/aplicacoes/{modeloId}/{anoInicio}` (o mesmo em `/insumos`) | Modelos e anos em que o item serve |
| `GET /estoque` (filtro `abaixoDoMinimo`), `GET /estoque/ean/{ean}`, `POST /estoque/entrada` e `/estoque/saida` | Saldo, reservado e disponível; a saída só usa o disponível |
| `GET /execucoes` (filtro `status`, padrão `NA_FILA` e `EM_EXECUCAO`) e `GET /execucoes/{osId}` | Fila de execução |
| `POST /execucoes/{osId}/diagnostico`, `/iniciar` e `/finalizar` | Ações do mecânico |
| `GET, POST /aquisicao/{osId}?token=...` | Confirmação ou recusa da compra dos itens que faltam |

As listagens de `/servicos`, `/pecas`, `/insumos` e `/estoque` são paginadas (`page` e `size`, padrão 20 e máximo 100).

## Catálogo inicial

O arquivo `app/src/main/resources/seed/catalogo.json` tem 32 serviços, 91 peças e 26 insumos, com aplicações para os 63 modelos do OS Service. Todo serviço tem peça e insumo para todo modelo, dentro dos anos em que ele foi vendido, e um teste confere isso.

- É carregado na subida, uma vez por versão do arquivo, só com o que ainda não existe. Item removido pela API não volta no próximo restart, e o saldo nunca é sobrescrito.
- Os IDs dos modelos são os das migrations do OS Service (`V2__seed.sql` e `V6__mais_modelos.sql`). Modelo novo entra nos dois.

O estoque tem faltas de propósito, para demonstrar `AGUARDANDO_AQUISICAO` com os veículos de exemplo:

| Veículo | Serviço | Situação |
|---|---|---|
| Corolla 2020 (`ABC1A23`) e Civic 2019 (`DEF2B34`) | 19, troca do radiador | Radiador sem saldo |
| Corolla 2020 (`ABC1A23`) e Civic 2019 (`DEF2B34`) | 14, amortecedores dianteiros | Tem 1, precisa de 2 |
| Gol 2021 (`GHI3C45`) e Spacefox 2011 (`JKL4D56`) | 27, kit de embreagem | Kit sem saldo |

## Saga e dados

- Comandos recebidos: `IniciarDiagnostico`, `ReservarItens`, `LiberarParaExecucao`, `LiberarReservas`, `CancelarExecucao` e `EncerrarDiagnostico`. As respostas vão para a outbox e dali para `g52-os-saga-replies`.
- Cada passo grava a execução, o estoque, a resposta e o ID da mensagem recebida numa única `TransactWriteItems`. Mensagem repetida é descartada; a execução tem lock otimista por versão.
- O diagnóstico escolhe, para cada tipo de peça e insumo do serviço, o item que serve no modelo e ano do veículo, preferindo o que tem saldo. Peça usa a quantidade do serviço; insumo usa a da aplicação.
- Na reserva, se faltar qualquer item nada é reservado: a execução fica `AGUARDANDO_AQUISICAO` e compras recebe o link por e-mail (sem SMTP, o link vai para o log). A confirmação dá entrada só no que falta e reserva tudo.
- A finalização dá baixa no estoque reservado. As compensações devolvem as reservas e sempre respondem, mesmo sem nada para desfazer.

## Estrutura

| Pasta | Conteúdo |
|---|---|
| `app/` | Código, testes e Dockerfile (com o agente do New Relic) |
| `infra/` | Terraform do serviço: ECR, role IRSA (com permissão nas filas pelo nome) e as tabelas DynamoDB. Um `terraform.tfvars` por ambiente em `infra/inventories` |
| `k8s/` | Namespace, service account, ConfigMap, Secret, Deployment, Service, Ingress e HPA |
| `.pipes.yml` | Configuração das pipelines e flag `destroy` de cada ambiente |

## Pipelines

Fluxo de branches igual ao dos outros repositórios do grupo: `feature/**`, `develop`, `release/*` e `main`.

| Workflow | Gatilho | O que faz |
|---|---|---|
| `1 - [FEAT] Build & PR` | Push em `feature/**` | Testes, cobertura, SonarCloud e PR para `develop` |
| `2 - [DEV] Build and Deploy` | Push em `develop` | Deploy em dev e PR para `release/vX.X.X` |
| `3 - [HOM] CI` | Push em `release/*` | Testes e cobertura, check do PR para `main` |
| `3 - [HOM] Deploy & Promote` | Merge do PR de `develop` em `release/*` | Deploy em hom e PR para `main` |
| `5 - [PROD] Deploy` | Push em `main` | Deploy em prod |

O deploy (`deploy.yml`) roda nesta ordem:

1. Testes com JaCoCo. O build falha com menos de 80% de cobertura de linhas ou de branches.
2. Análise no SonarCloud, com espera pelo quality gate (só na `main`, limite do plano gratuito).
3. Terraform do serviço.
4. Imagem no ECR, com a tag do commit.
5. Manifestos no EKS, com rollout e um teste em `/execution/info` pelo ALB.

Com `destroy: true` no `.pipes.yml`, o mesmo fluxo remove os manifestos e depois a infraestrutura do serviço. O serviço precisa ser destruído antes do EKS, porque o Terraform consulta o cluster.

## Testes e cobertura

[![Quality gate](https://sonarcloud.io/api/project_badges/measure?project=Teplotax_g52-execution-service-tech-challenge&metric=alert_status)](https://sonarcloud.io/summary/overall?id=Teplotax_g52-execution-service-tech-challenge)
[![Cobertura](https://sonarcloud.io/api/project_badges/measure?project=Teplotax_g52-execution-service-tech-challenge&metric=coverage)](https://sonarcloud.io/summary/overall?id=Teplotax_g52-execution-service-tech-challenge)

| Testes | Linhas | Branches | Mínimo |
|---|---|---|---|
| 63 | 99,0% | 85,8% | 80% |

Medido com o JaCoCo em 29/12/2026. O número atual sai no resumo de cada execução do [CI](https://github.com/Teplotax/g52-execution-service-tech-challenge/actions), com o relatório completo no artefato `jacoco`. Os badges são da última análise da `main`.

## Configuração no GitHub

| Nome | Tipo | Onde | Uso |
|---|---|---|---|
| `AWS_ACCOUNT_ID` | Variável | Repositório | Role de deploy e bucket do state do Terraform |
| `SONAR_TOKEN` | Secret | Repositório | Análise no SonarCloud; sem ele a etapa é pulada com aviso |
| `NEW_RELIC_LICENSE_KEY` | Secret | Ambiente | Liga o agente do New Relic; sem ele o agente fica desligado |

## Rodando localmente

```bash
cd app
./mvnw verify
```

Os testes usam o DynamoDB Local embutido, com as mesmas tabelas e índices do Terraform, sem Docker. O relatório de cobertura fica em `app/target/site/jacoco/index.html`.

Para subir a aplicação é preciso ter as tabelas: as de dev na AWS (`DYNAMODB_TABELA_CATALOGO`, `DYNAMODB_TABELA_EXECUCOES` e `DYNAMODB_TABELA_MENSAGENS`) ou um DynamoDB Local em `DYNAMODB_ENDPOINT`. Sem a Lambda e sem o SQS:

```bash
AUTH_ENABLED=false SQS_CONSUMIR=false OUTBOX_PUBLICAR=false ./mvnw spring-boot:run
```

A aplicação sobe na porta 8080, e `GET /execution/info` devolve o nome do serviço e o ambiente.

## Repositórios do projeto

| Repositório | Conteúdo |
|---|---|
| [g52-os-service-tech-challenge](https://github.com/Teplotax/g52-os-service-tech-challenge) | OS Service e orquestrador da saga |
| [g52-billing-service-tech-challenge](https://github.com/Teplotax/g52-billing-service-tech-challenge) | Billing Service |
| [g52-execution-service-tech-challenge](https://github.com/Teplotax/g52-execution-service-tech-challenge) | Execution Service |
| [g52-infra-eks-tech-challenge](https://github.com/Teplotax/g52-infra-eks-tech-challenge) | Cluster EKS e observabilidade |
| [g52-infra-rds-tech-challenge](https://github.com/Teplotax/g52-infra-rds-tech-challenge) | Banco do OS Service |
| [g52-infra-sqs-tech-challenge](https://github.com/Teplotax/g52-infra-sqs-tech-challenge) | Filas SQS e DLQs de todos os serviços |
| [g52-infra-gateway-tech-challenge](https://github.com/Teplotax/g52-infra-gateway-tech-challenge) | REST API do API Gateway |
| [g52-api-tech-challenge-v1-ext](https://github.com/Teplotax/g52-api-tech-challenge-v1-ext) | Contrato OpenAPI |
| [g52-lambda-tech-challenge](https://github.com/Teplotax/g52-lambda-tech-challenge) | Autenticação |
| [g52-app-tech-challenge](https://github.com/Teplotax/g52-app-tech-challenge) | Monolito da Fase 3 e documentação de arquitetura |
