# Hotbar Locker — migração para 11 targets em oito fases

## Resumo e decisões

Adotar a estrutura atual do `vertical-trapdoors`, conferida no commit `0173f4a`: builds independentes por versão do Minecraft, fontes compartilhadas, adaptadores por loader e manifesto central para build, verificação e publicação.

A referência será a implementação atual do vizinho. Seu [plano original](../../vertical-trapdoors/docs/plano-multiloader-multiversao.md) ainda menciona um `targets.json` que foi substituído por `.github/mod-pipeline.json`.

Decisões confirmadas:

- Preservar Forge 1.21.1: **11 targets no total**.
- Migrar os quatro targets existentes juntos na fundação.
- Adicionar uma combinação nova por fase posterior.
- Adotar o `mc-ci` completo.
- Validar Create onde houver uma versão compatível publicada.
- Automatizar builds, inspeção de JARs, testes unitários e GameTests; deixar a aceitação visual, sonora, de controles e multiplayer com o usuário.

| Minecraft | Loaders finais | Java | Gradle |
|---|---|---:|---:|
| 1.20.1 | Forge, Fabric | 17 | 8.11.1 |
| 1.21.1 | Forge, NeoForge, Fabric | 21 | 8.11.1 |
| 26.1.2 | NeoForge, Fabric | 25 | 9.4.0 |
| 26.2 | NeoForge, Fabric | 25 | 9.5.1 |
| 26.3 | NeoForge, Fabric | 25 | 9.6.0 |

A investigação inicial foi somente de leitura. Nenhum build ou teste foi executado durante o planejamento. Os critérios abaixo são entregas futuras, não evidências de implementação concluída.

## Arquitetura e contratos

### Organização

```text
gradle.properties                 identidade e versão únicas
gradle/target-conventions.gradle  convenções comuns de build
shared/                          regras, recursos e testes reutilizáveis
targets/<minecraft>/             build independente e wrapper próprio
targets/<minecraft>/src/         código vanilla específico da versão
targets/<minecraft>/<loader>/    entrada, rede, cliente, metadata e testes
.github/mod-pipeline.json        fonte única da matriz ativa
tools/check_jar.py               inspeção do artefato de produção
```

- Manter `com.radaeli.hotbarlocker`, `hotbarlocker` e os identificadores existentes.
- Separar regras puras de acesso ao Minecraft. As regras e os testes independentes devem funcionar em Java 17; cada target recompila as fontes necessárias com sua toolchain.
- Separar a lógica da animação das chamadas de desenho. Preservar cores, geometria, duração e ordem das camadas atuais.
- Colocar inventário, persistência, HUD e Mixins específicos nas fontes da versão. Compartilhar implementações entre versões somente após confirmar assinaturas e comportamento; cada classe terá uma única origem por compilação.
- Separar fontes cliente e comuns, incluindo a classificação dos Mixins.

### Compatibilidade pública

Preservar a assinatura e o comportamento de `HotbarLockerApi.findReplacementSlot(Player, int)`, a chave persistida `HotbarLockerLocks`, os controles e os identificadores de rede existentes.

O port deve conservar:

- Preferência por slots vazios desbloqueados.
- Proteção contra substituição automática e limpeza do inventário Criativo.
- Seleção, movimentação e uso manual dos itens.
- Persistência dos bloqueios, sincronização e comportamento após respawn.
- Molduras, cadeados, animações, mensagens e sons.
- Create opcional, com adaptadores compatíveis com cada versão efetivamente testada.

### Build e pipeline

A raiz usará Gradle 9.4.0 com JDK 25 para coordenar subprocessos. Cada subprocesso executará o wrapper da versão com seu JDK correto.

- Criar `build-<loader>-<minecraft>` e `ci-<loader>-<minecraft>` derivados do manifesto.
- Criar `buildAll` e `verifyAll`, com execução sequencial local.
- Preservar `verifyScaffold` e `verifyForge1201` como aliases dos novos caminhos.
- Padronizar a saída em `hotbarlocker-<versão>+<minecraft>-<loader>.jar`.
- Propagar `-Pmod_version` até os builds filhos, metadata e verificação.
- Usar os workflows centrais de CI, tags e release, substituindo os workflows locais equivalentes.
- Configurar o projeto CurseForge **1702281**, confirmado na [página oficial](https://www.curseforge.com/minecraft/mc-mods/hotbar-locker).
- Incluir tarefas VS Code de build, verificação e execução por target, além das agregadas, sem caminhos pessoais fixos de JDK.

## Implementação faseada

### Fase 1 — fundação e migração dos quatro targets atuais

**Trabalho**

1. Registrar o baseline dos quatro artefatos antes da reorganização, executando as verificações atuais e separando eventuais falhas preexistentes.
2. Migrar Forge 1.20.1 e os três loaders 1.21.1 para os builds independentes.
3. Extrair fontes compartilhadas e separar cliente/comum.
4. Desacoplar os testes puros de `common` da compilação NeoForge. Mover verificações de metadata, classes e Mixins para verificações específicas dos artefatos.
5. Preservar refmap, mappings extras e reobfuscação Forge 1.20.1; auditar também o empacotamento de produção Forge 1.21.1.
6. Implementar manifesto, coordenador, verificador de JARs, integração `mc-ci` e tarefas VS Code.
7. Preservar o smoke test gráfico Forge existente como ferramenta opcional, fora dos gates automáticos escolhidos.

Manter inicialmente as dependências dos quatro targets atuais. Isso permite avaliar a reorganização sem misturá-la com atualização de loaders.

**Aceite:** quatro JARs verificados, testes existentes preservados, GameTests Forge 1.20.1 e smoke de servidor NeoForge funcionando pelos novos caminhos.

### Fase 2 — NeoForge 26.1.2

- Usar os pins do vizinho: NeoForge `26.1.2.124` e ModDevGradle `2.0.148`.
- Portar inventário, pick block, persistência, sincronização e ciclo de vida do jogador.
- Adaptar HUD, limpeza no Criativo e controle à API resolvida dessa versão.
- Extrair o conjunto de GameTests reutilizável para exercitar os hooks reais do inventário.
- Incorporar Create somente com artefato compatível publicado.

O HUD exige adaptação ao fluxo moderno de extração de estado; copiar apenas as chamadas antigas de `GuiGraphics` não basta. [Primer oficial 26.1](https://docs.neoforged.net/primer/docs/26.1/)

**Aceite:** cinco targets verdes, com persistência, inventário e rede cobertos automaticamente no novo target.

### Fase 3 — Fabric 26.1.2

- Usar Loom `1.15.5`, Loader `0.20.1` e Fabric API `0.155.3+26.1.2`.
- Reutilizar as fontes vanilla compatíveis da fase anterior.
- Implementar entrada, transporte de rede, eventos e cliente Fabric.
- Gerar o JAR de produção pelo modo sem remapeamento utilizado no vizinho.
- Adaptar o executor dos testes de integração ao Fabric.

**Aceite:** seis targets verdes; equivalência funcional dos testes entre os dois loaders 26.1.2.

### Fase 4 — Fabric 1.20.1

- Usar Loom `1.9.2`, Loader `0.17.2` e Fabric API `0.92.6+1.20.1`.
- Reutilizar os hooks vanilla compatíveis do Forge 1.20.1.
- Adaptar a rede legada, eventos de jogador, registro do controle e sincronização do pick Criativo.
- Gerar e verificar o artefato remapeado.
- Validar Toolbox contra uma distribuição Fabric compatível, quando disponível.

**Aceite:** sete targets verdes, mantendo Java 17 e proteção do inventário nos dois loaders 1.20.1.

### Fase 5 — NeoForge 26.2

- Usar NeoForge `26.2.0.93` e ModDevGradle `2.0.148`.
- Revisar as diferenças de inventário, persistência, rede e HUD em relação a 26.1.2.
- Compartilhar somente os hooks cujos descritores e testes continuarem compatíveis.

**Aceite:** oito targets verdes, com o novo target passando no conjunto completo de testes aplicáveis.

### Fase 6 — Fabric 26.2

- Usar Loom `1.17.7`, Loader `0.20.1` e Fabric API `0.161.0+26.2`.
- Adaptar o transporte e os eventos Fabric às fontes vanilla validadas na fase anterior.
- Verificar o JAR de produção e executar os testes equivalentes.

**Aceite:** nove targets verdes.

### Fase 7 — NeoForge 26.3

- Usar NeoForge `26.3.0.83` e ModDevGradle `2.0.148`.
- Revisar novamente HUD, entrada, inventário e persistência.
- Adaptar registro e processamento do controle ao backend SDL, preservando a tecla inicialmente sem atribuição e a possibilidade de remapeamento. [Primer oficial 26.3](https://docs.neoforged.net/primer/docs/26.3/)

**Aceite:** dez targets verdes; entregar checklist específico de controles e apresentação para validação manual.

### Fase 8 — Fabric 26.3 e fechamento

- Usar Loom `1.17.7`, Loader `0.20.1` e Fabric API `0.162.0+26.3`.
- Adaptar os pontos Fabric e executar os mesmos cenários da fase anterior.
- Concluir tarefas VS Code e remover referências aos diretórios antigos.
- Atualizar guias técnicos, requisitos do README e documentação EN/PT-BR no `mod-docs`.
- Validar o portal com seus comandos de check e build.
- Executar a matriz final completa com o código estabilizado.

**Aceite:** 11 JARs verificados, matriz cumulativa passando e documentação consistente com o suporte entregue.

## Testes e critérios de entrega

Cada fase entrega o novo JAR, relatórios e regressão dos targets anteriores.

**Verificação automatizada**

- Regras: máscaras válidas, limites dos slots, ordem circular e escolha de destino.
- Integração: hotbar parcialmente ou totalmente bloqueada, inventário cheio, item existente, pick Criativo e Survival, preservação de quantidade e componentes.
- Persistência e rede: salvar/carregar, reconexão, respawn, sincronização e rejeição de slots inválidos.
- Artefatos: metadata expandido, versão exata do jogo, bytecode correto, recursos, classes e Mixins declarados, mappings/refmaps quando aplicáveis e ausência de código de teste ou de outros loaders.
- Create: inicialização sem o mod e testes com a distribuição real quando suportada. Ausência de versão publicada será registrada na matriz interna, sem bloquear o target base.

**Aceitação manual pelo usuário**

HUD, animações de lock/unlock, seleção dourada, sons, escalas da interface, controles remapeados, limpeza do Criativo, pick block e multiplayer real. Os relatórios distinguirão aprovação automatizada dessas verificações.

## Premissas e limites

- Uma linha de código mantida na `main`; sem branches permanentes por versão.
- Minecraft 26.4 fica fora desta matriz.
- Os pins novos vêm do snapshot investigado do `vertical-trapdoors`; a resolução e os testes de cada fase confirmarão sua aplicabilidade ao Hotbar Locker.
- A entrega técnica pode avançar enquanto a aceitação manual permanece registrada como pendente.
- Este plano é documentação interna. O portal documentará apenas comportamento entregue.
- Sem bump, commit, push, tag ou publicação nesta implementação, salvo pedido posterior. A configuração do fluxo de release será validada sem disparar uma release.
