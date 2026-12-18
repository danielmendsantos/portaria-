# Ações do app (mapa para comandos por voz)

Este documento lista o que o app faz quando você toca em cada botão.
Cada ação vale para a fala: quando você fala, o app deve executar o mesmo botão.

Como ler: **O que você pode falar** → **Botão no app (onde fica)** → **Função no código** → **O que acontece**.

## Início (tela "Início" = `#entrada`)

| O que você pode falar | Botão no app | Função | O que acontece |
|---|---|---|---|
| "Daniel" / "registrar Daniel" / "entrada do Daniel" | toque no nome, na lista de Funcionários | `doEnter(pid)` | registra a entrada sem veículo |
| "Daniel entrou de carro" / "Daniel veio de moto" | toque no nome que tem veículo → escolhe o veículo | `pickVeh` → `carEntry(carId)` | registra a entrada com o veículo; quem veio junto vai como carona |
| "Daniel entrou de carro com Luiz e Pedro" | escolher o veículo e marcar os passageiros → **Registrar entrada** | `carEntry` (botão `#go`) | registra motorista e caronas no mesmo grupo |
| "Daniel veio sem o carro" | **Daniel veio sem o carro** | `pvN` / `noV` | entrada sem veículo para quem tem carro |

## Entrada (tela `#saida`, quem está dentro)

| O que você pode falar | Botão no app | Função | O que acontece |
|---|---|---|---|
| "Saída do Daniel" / "Daniel saiu" | **Marcar saída** (ficha da pessoa) | `doExit(ids, drvId)` | marca a saída; se for motorista, sai junto com o grupo |
| "Alterar horário da entrada do Daniel para 8 e 15" | **Alterar horário da entrada** | `inSheet` / `horaGrupo` | muda a hora da entrada (o dia não muda); motorista muda o grupo junto |
| "Tirar Daniel da entrada" / "remover Daniel da lista de entrada" | **Tirar da lista de entrada** | `xR` | tira a entrada de hoje (a confirmar: apaga o registro ou só tira da lista) |
| "Trocar Daniel por Luiz" | **Trocar por outra pessoa** (na ficha da saída) | `sw` | troca a pessoa do registro |

## Saída (tela `#saidos`, quem já saiu)

| O que você pode falar | Botão no app | Função | O que acontece |
|---|---|---|---|
| "Tirar Gabriela da saída" / "volte a Gabriela para a entrada" / "desfaz a saída da Gabriela" | **Tirar da lista de saída · volta para Entrada** | `un` (reabre a visita) | a pessoa volta para quem está dentro; se for motorista, quem saiu com ele também volta |
| "Apagar o registro da Gabriela" / "apagar a entrada da Gabriela" | **Apagar registro · volta para Início** | `xD` | apaga o registro de hoje; a pessoa volta para a lista do Início |
| "Mudar o horário de saída da Gabriela para 17 e 30" | **Corrigir horário** (campos Entrada/Saída) | `reEnter` / `visitSheet` (`eOut`) | muda a hora da saída |

## Cadastro de pessoas (tela `#cadastros`)

| O que você pode falar | Botão no app | Função | O que acontece |
|---|---|---|---|
| "Cadastrar João" / "novo funcionário João" | **Cadastrar** / **Novo cadastro** | `new` (folha de cadastro) | cria o funcionário |
| "Cadastrar várias pessoas" / "cadastrar Ana, Luiz e Pedro" | **Cadastrar várias pessoas** | `lotem` / `loteReview` | cadastra a lista de nomes |
| "Cadastrar pela foto de uma lista" | **Cadastrar pela foto de uma lista** | `lote` / `loteStart` | lê os nomes da foto |
| "João com Fiat Toro" / "João tem um Fiat Toro" | **Veículos** → **Carro** / **Moto** (cadastro de veículo) | `carSheet` | cadastra o veículo com marca, modelo e placa |
| "Apagar o carro do João" | **Apagar veículo** | `xD` (folha do veículo) | apaga o veículo |
| "Promover Ana a funcionário" | **Promover a funcionário** (aba Teste) | `prom` | a pessoa de teste vira funcionário |
| "Tirar Ana do teste" | **Remover do teste** | `rem` | remove da lista de teste |

## Relatório (tela `#relatorio`)

| O que você pode falar | Botão no app | Função | O que acontece |
|---|---|---|---|
| "Gerar o PDF do dia" | **Gerar PDF** | `pdf` | gera o PDF do dia (uma vez só) |
| "Enviar o PDF" | **Enviar PDF** | `pdfwa` | envia pelo WhatsApp / compartilhar |
| "Ver o PDF" | **Ver PDF** | `pdfview` | abre o PDF gerado |
| "Planilha" / "exportar CSV" | **Planilha** | `csv` | gera a planilha do período |
| "Mostrar o mês" | **Por mês** / **Por dia** | `U.rmode` | troca entre dia e mês |

## Configurações (menu → Configurações)

| O que você pode falar | Botão no app | Função | O que acontece |
|---|---|---|---|
| "Trocar de perfil" | **Trocar de perfil** | `logout` | sai do controlador e volta para a tela de senha |
| "Trocar minha senha" | **Trocar minha senha** | `changePin` | troca a senha |
| "Tirar a saída do plantão" (etc.) | opções do PDF | `CFG.*` | liga/desliga opções do PDF |

## Ainda não mapeado

- Avisos (recados, ocorrências, férias, afastamento, pedidos de remoção)
- Login e controladores de acesso (além de trocar de perfil e senha)
- Backup, restaurar, pasta Downloads/Portaria, Google Drive
- Redefinir aplicativo
- Histórico do sistema

## Pontos a confirmar

- "Tirar da lista de entrada" (`xR`): hoje não está claro se apaga o registro ou só tira da lista de entrada. Confirme qual você quer.
- "Apagar registro" (`xD`) e "Tirar da lista de saída" (`un`) têm efeitos diferentes. Confirme quando usar cada um.
