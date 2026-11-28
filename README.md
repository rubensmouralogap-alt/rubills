# Rubills 1.0

App de finanças pessoais, offline, em duas versões com as mesmas funções:

- **Web (iPhone, Android, computador):** https://rubensmouralogap-alt.github.io/rubills/ — abra no Safari e toque em Compartilhar → "Adicionar à Tela de Início". Código em `web/`.
- **Android nativo (APK):** Kotlin + Jetpack Compose, com banco local (Room). Código em `app/`.

Os dados ficam só no aparelho. O backup (.json) é o mesmo nas duas versões.

## Como gerar o APK (versão Android)

### Opção A — GitHub (sem instalar nada)
1. Crie um repositório novo (pode ser privado) em github.com.
2. Envie esta pasta inteira para ele (botão **Add file → Upload files**, arrastando o conteúdo da pasta, inclusive a pasta `.github`).
3. Abra a aba **Actions**. O fluxo **Gerar APK do Rubills** roda sozinho (leva ~5 min).
4. Quando ficar verde, clique nele e baixe **Rubills-apk** em *Artifacts*. Dentro do .zip está o `app-release.apk`.
5. No celular, abra o APK e permita "instalar apps desconhecidos" quando o Android pedir.

> Dica: se o upload pelo navegador não pegar a pasta `.github`, crie o arquivo `.github/workflows/build-apk.yml` pelo botão **Add file → Create new file** e cole o conteúdo dele.

### Opção B — Android Studio
1. Abra a pasta no Android Studio (Ladybug ou mais novo).
2. Espere o Gradle sincronizar.
3. Menu **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
4. O arquivo sai em `app/build/outputs/apk/`.

O APK de release é assinado com a chave de debug, o que basta para uso pessoal. Para publicar na Play Store, crie uma chave própria.

## O que está no 1.0 (29 user stories)

| Módulo | O que faz |
| --- | --- |
| M1 Início e renda | Configuração inicial (renda, saldo, dia do salário), abrir o mês |
| M2 Lançamento rápido | Botão "Lançar" com teclado numérico; só o valor é obrigatório. Detalhes opcionais: descrição, data, categoria, cartão, parcelas, fixa. Editar e excluir |
| M3 Fixas | Cadastro, "marcar como paga" com ajuste do valor, parcelados no saldo |
| M4 Categorias | 11 categorias padrão, criar, editar, arquivar |
| M5 Metas | Valor-alvo, prazo, prioridade, guardar/retirar avulso, estimativa de chegada |
| M6 Plano do mês | 70/30, 50/30/20, 80/20 ou regra própria; sugestão por meta com o "porquê"; aceitar, ajustar ou pular |
| M7 Conferir saldo | Informar o saldo do banco; a diferença vira "Não identificado" |
| M8 Saúde financeira | Saldo, gasto por dia, ritmo, nota (Saudável/Atenção/Crítico), gastos por categoria vs. mês anterior |
| M9 Dados | Extrato com filtros, backup/restauração em JSON, exportação CSV |
| M10 Cartões | Melhor dia e vencimento, fatura calculada por compra e parcela, confirmação no vencimento (total, parte ou não paga), dívida levada para a próxima fatura |

Ficaram para as versões 1.1 e 1.2: rendas extras redistribuídas, limites por categoria, alertas e notificações, resumo do dia por categoria, meses anteriores, bloqueio por digital.

## Regras de cálculo (resumo)
- **Mês** começa no dia do salário.
- **Gasto livre** = renda × % de gastos − fixas − parcelas de cartão do mês.
- **Pode gastar por dia** = (gasto livre − já gasto) ÷ dias que faltam.
- **Cartão**: fechamento = véspera do melhor dia. A compra cai na fatura do próximo fechamento; só sai do saldo quando você confirma o pagamento.
- **Sugestão**: metas com prazo recebem primeiro (falta ÷ meses); o resto vai para metas sem prazo por prioridade.

As regras estão em `app/src/main/java/com/rubills/app/domain/Finance.kt`, com testes em `app/src/test`.
