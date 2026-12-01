# PLANO DE IMPLEMENTAÇÃO — ASSISTENTE DE IA
## V Fluent Voice | Experiência conversacional, voz neural feminina e interface expansível

**Versão:** 2.0 — Revisão executiva e técnica  
**Status:** Aprovado com alterações obrigatórias  
**Plataforma:** Android  
**Direção visual:** Minimalista, premium e tecnológica  
**Objetivo:** Transformar o Assistente de IA em uma experiência conversacional natural, agradável e integrada à identidade do V Fluent Voice.

---

# 1. VISÃO DO PRODUTO

## 1.1. Conceito central

Evoluir o Assistente de IA do V Fluent Voice para oferecer uma experiência conversacional moderna, inspirada na fluidez de interação do ChatGPT mobile, mas com identidade visual própria.

A atualização contempla três pilares:

1. **Experiência conversacional:** respostas naturais, interface limpa, histórico organizado e interação intuitiva.
2. **Experiência de áudio:** voz feminina neural exclusiva do Assistente de IA, com reprodução sob demanda e qualidade sonora aprimorada.
3. **Experiência visual:** painel expansível que permite alternar entre uma gaveta inferior e uma interface de tela inteira.

O Assistente de IA deve funcionar como um módulo independente dentro do aplicativo, sem modificar ou interferir nos recursos existentes de tradução, Modo Voz, Chat ou configurações gerais.

## 1.2. Posicionamento e finalidade

O assistente deve ser um recurso de apoio à comunicação e à compreensão entre idiomas.

Sua especialidade deve estar relacionada a:

- Explicações de expressões e construções linguísticas.
- Diferenças entre traduções literais e expressões naturais.
- Contexto cultural e regional.
- Gírias, informalidade e regionalismos.
- Alternativas de comunicação utilizadas por falantes nativos.
- Pronúncia e compreensão de expressões.
- Dúvidas gerais apresentadas pelo usuário.

O assistente poderá responder a perguntas de diferentes assuntos, mas deve apresentar excelência principalmente nas questões relacionadas à comunicação intercultural.

**Diretriz:** não transformar o assistente em um chatbot genérico desconectado da proposta principal do V Fluent Voice.

---

# 2. ESCOPO E REGRAS DE PRESERVAÇÃO

Antes de qualquer alteração, analisar a arquitetura atual do aplicativo e identificar os componentes envolvidos.

As seguintes regras são obrigatórias:

- Não modificar o funcionamento do tradutor principal.
- Não alterar os seletores de voz existentes.
- Não modificar as configurações de voz do Modo Voz e do Chat.
- Não alterar permissões ou configurações gerais sem necessidade.
- Não substituir componentes globais que possam afetar outras funcionalidades.
- Não duplicar serviços ou estados que já possam ser reutilizados adequadamente.
- Não remover funcionalidades existentes durante a atualização.
- Não realizar refatorações não relacionadas ao escopo deste projeto.

A nova identidade vocal será exclusiva do Assistente de IA.

O gerenciamento de estado, a reprodução de áudio e as chamadas de IA deverão possuir responsabilidades isoladas, evitando dependências desnecessárias com o tradutor principal.

**Regra de segurança:** preservar o comportamento atual do aplicativo fora do módulo atualizado.

---

# 3. EXPERIÊNCIA DO USUÁRIO E INTERFACE

## 3.1. Acesso ao assistente

O acesso continuará disponível pelo menu hambúrguer superior esquerdo, em qualquer modo do aplicativo.

Ao selecionar Assistente de IA, abrir o painel inferior expansível.

## 3.2. Painel expansível: gaveta e tela inteira

O painel deverá possuir dois estados principais.

### Estado inicial — Gaveta

- Ocupa aproximadamente 68% da altura disponível da tela.
- Cantos superiores arredondados de 28.dp.
- Fundo escurecido atrás do painel.
- Alça visual discreta na região superior.
- Cabeçalho com identificação do assistente e controles de ação.
- Área de conversa com rolagem independente.
- Barra de entrada posicionada na região inferior.

### Estado expandido — Tela inteira

O usuário poderá expandir o painel de duas maneiras:

1. Tocar no botão de setas diagonais no cabeçalho.
2. Arrastar a alça superior ou região permitida do cabeçalho para cima.

Ao expandir:

- O painel ocupará toda a área disponível, respeitando as barras do sistema.
- Os cantos superiores deverão assumir aparência adequada ao modo de tela inteira.
- O conteúdo e o histórico deverão permanecer na mesma posição lógica.
- A animação deverá ser suave, sem reinicializar a conversa.

### Retorno à gaveta

O usuário poderá:

- Tocar no botão de diminuir.
- Arrastar o painel para baixo.
- Utilizar o botão Voltar do Android.

O botão Voltar deverá primeiro recolher o painel quando estiver expandido. Somente uma segunda ação deverá fechá-lo.

Na gaveta, um gesto descendente poderá fechar o painel, desde que não entre em conflito com a rolagem da conversa.

**Importante:** os gestos nunca devem impedir a utilização normal da interface.

## 3.3. Conversa estilo ChatGPT

A interface deverá seguir uma apresentação editorial limpa, com foco na leitura.

### Estado inicial

Quando não houver mensagens:

- Emblema discreto do assistente.
- Título centralizado: "Como posso ajudar hoje?"
- Texto secundário curto e acolhedor.
- Sugestões de perguntas em chips compactos.
- Barra de entrada na parte inferior.

As sugestões deverão facilitar o primeiro contato sem ocupar espaço excessivo.

Exemplos:

- Explique uma expressão.
- Como um nativo diria isso?
- Qual a diferença entre essas palavras?
- Ajude-me a entender uma tradução.

### Mensagens do usuário

- Alinhamento à direita.
- Pílulas com fundo azul elétrico translúcido.
- Bordas arredondadas.
- Espaçamento consistente entre mensagens.
- Suporte a mensagens com múltiplas linhas.

### Respostas do assistente

- Alinhamento à esquerda.
- Texto diretamente sobre o fundo principal.
- Sem caixas pesadas ao redor de cada resposta.
- Tipografia confortável.
- Hierarquia visual para títulos, listas e destaques.
- Espaçamento adequado entre parágrafos.
- Indicador discreto de geração durante o streaming.

O texto deverá ser apresentado corretamente, sem exibir marcações Markdown cruas.

### Formatação das respostas

Implementar tratamento de conteúdo para:

- Negrito.
- Itálico.
- Listas ordenadas.
- Listas não ordenadas.
- Quebras de parágrafo.
- Links, quando aplicáveis.

O sistema deverá interpretar as marcações antes de apresentar o conteúdo.

Não remover indiscriminadamente caracteres que possam fazer parte de códigos, exemplos ou textos linguísticos.

O prompt do modelo deverá privilegiar uma comunicação natural, evitando formatação excessiva, especialmente em saudações e respostas curtas.

---

# 4. BARRA DE ENTRADA E INTERAÇÕES

## 4.1. Campo de entrada

A barra inferior deverá apresentar:

- Campo arredondado.
- Fundo secundário.
- Suporte a múltiplas linhas.
- Expansão vertical conforme o conteúdo.
- Botão de microfone integrado.
- Botão circular de envio.

A barra deverá respeitar o teclado do Android e nunca ficar encoberta.

## 4.2. Botão dinâmico

O botão principal deverá alternar conforme o estado do assistente:

**Estado de digitação:**

- Exibir botão Enviar.
- Permitir envio pelo botão ou ação de envio do teclado.

**Estado de geração:**

- Substituir Enviar por Parar.
- Exibir um ícone quadrado de interrupção.
- Cancelar a geração ativa ao ser acionado.

A interrupção deverá preservar o conteúdo que já foi recebido.

Não deverá iniciar outra solicitação enquanto uma geração incompatível ainda estiver ativa.

## 4.3. Ditado por voz

O microfone deverá permitir ditar perguntas.

Requisitos:

- Reaproveitar a infraestrutura de permissão de áudio existente.
- Utilizar o mecanismo de reconhecimento de fala disponível no projeto.
- Inserir o texto reconhecido no campo de entrada.
- Permitir edição antes do envio.
- Apresentar estados claros de gravação, reconhecimento e erro.
- Encerrar o ditado adequadamente quando o usuário cancelar ou fechar o painel.

O ditado não deverá enviar automaticamente a pergunta sem uma ação explícita do usuário.

## 4.4. Barra de ações por resposta

Cada resposta concluída deverá apresentar três ações:

**Ouvir**

- Solicita a síntese de voz daquela resposta.
- Exibe indicador de carregamento durante a preparação.
- Alterna para Parar durante a reprodução.

**Copiar**

- Copia o texto limpo.
- Não inclui marcações Markdown.
- Exibe confirmação visual temporária.

**Regenerar**

- Solicita outra resposta para a mesma pergunta.
- Substitui a resposta anterior sem duplicar a mensagem do usuário.
- Preserva o contexto necessário da conversa.

Durante uma nova geração, as ações incompatíveis deverão ser temporariamente desabilitadas.

## 4.5. Rolagem da conversa

Implementar botão flutuante discreto para retornar ao final da conversa.

Comportamento:

- Aparece quando o usuário se afasta significativamente do final.
- Desaparece quando retorna à posição inferior.
- Não interfere na leitura de mensagens anteriores.
- Não força a rolagem automática enquanto o usuário estiver lendo mensagens antigas.

Durante uma resposta em streaming, a rolagem automática deverá ocorrer somente quando o usuário estiver acompanhando o final da conversa.

---

# 5. IDENTIDADE VISUAL

Preservar integralmente a paleta oficial do V Fluent Voice.

| Elemento | Cor |
|---|---|
| Fundo principal | `#071426` |
| Superfície secundária | `#0D2038` |
| Acento ciano | `#69DFFF` |
| Azul elétrico | `#168BFF` |
| Texto principal | `#F5FAFF` |
| Texto secundário | `#8DAFCB` |

### Diretrizes de interface

- Minimalismo escuro premium.
- Ausência de elementos decorativos desnecessários.
- Hierarquia tipográfica clara.
- Animações suaves e funcionais.
- Contraste adequado.
- Áreas de toque de pelo menos 48.dp.
- Espaçamento confortável entre mensagens.
- Consistência com os demais componentes do aplicativo.

### Responsividade

A interface deverá respeitar:

- WindowInsets.
- Barra de status.
- Barra de navegação.
- Teclado virtual.
- Diferentes resoluções.
- Diferentes densidades de tela.
- Fontes ampliadas.
- Orientação horizontal.

A rolagem da conversa deverá ser independente da rolagem de outros componentes do aplicativo.

---

# 6. MOTOR CONVERSACIONAL DE IA

## 6.1. Modelo e integração

Utilizar Firebase AI Logic como camada de integração com os modelos Gemini, preservando a arquitetura existente quando tecnicamente adequada.

O modelo conversacional deverá ser escolhido após verificar:

- Disponibilidade atual no Firebase AI Logic.
- Compatibilidade com o SDK utilizado.
- Suporte a streaming.
- Limites de contexto.
- Latência.
- Cotas gratuitas.
- Condições de faturamento.
- Estágio de disponibilidade e ciclo de vida do modelo.

Não fixar um modelo descontinuado ou indisponível.

O identificador do modelo deverá ficar centralizado na configuração do serviço, evitando espalhar dependências por diferentes arquivos.

**Critério de escolha:** priorizar equilíbrio entre qualidade de resposta, velocidade, estabilidade e custo.

## 6.2. Comportamento conversacional

O prompt do sistema deverá estabelecer:

- Linguagem natural e fluida.
- Respostas claras e objetivas.
- Adaptação ao idioma utilizado pelo usuário.
- Explicações contextualizadas.
- Exemplos quando forem úteis.
- Ausência de negritos desnecessários.
- Não repetir informações sem necessidade.
- Não inventar informações quando não souber responder.
- Evitar respostas excessivamente formais.
- Respeitar a intenção original da pergunta.

O assistente deverá compreender perguntas de acompanhamento e referências a mensagens anteriores.

## 6.3. Streaming

As respostas deverão aparecer progressivamente.

Requisitos:

- Exibição incremental do texto.
- Indicador visual de geração.
- Atualização eficiente da interface.
- Cancelamento cooperativo.
- Preservação do texto já recebido.
- Tratamento de interrupções de rede.
- Evitar atualizações excessivas que prejudiquem a rolagem.

Ao tocar em Parar, cancelar a operação ativa e liberar seus recursos.

## 6.4. Histórico e contexto

Separar duas responsabilidades:

**Histórico visual:**

- Representa as mensagens exibidas ao usuário.
- Permite consultar conversas anteriores.
- Não deve ser limitado arbitrariamente a dez mensagens.

**Contexto enviado ao modelo:**

- Deve possuir limite configurável de tokens.
- Deve preservar as mensagens recentes.
- Deve manter a sequência de perguntas e respostas.
- Não deve separar mensagens dependentes umas das outras.
- Deve excluir conteúdo irrelevante quando necessário.

O limite deverá respeitar a capacidade real do modelo escolhido.

A seleção de contexto deverá ser feita pelo serviço conversacional, não diretamente pela interface.

## 6.5. Persistência

Implementar armazenamento local das conversas.

Requisitos mínimos:

- Manter conversas após fechar o painel.
- Recuperar conversas após reiniciar o aplicativo.
- Permitir iniciar uma nova conversa.
- Permitir excluir uma conversa.
- Manter mensagens na ordem correta.
- Evitar perda de mensagens já recebidas.

A sincronização em nuvem não é obrigatória nesta primeira versão.

A persistência deverá respeitar as regras de privacidade e exclusão de dados.

---

# 7. MOTOR DE VOZ FEMININA NEURAL

## 7.1. Escopo

A voz feminina neural será utilizada exclusivamente pelo Assistente de IA.

As configurações de voz das demais funcionalidades deverão permanecer intactas.

A reprodução será exclusivamente sob demanda, acionada pelo botão Ouvir.

## 7.2. Modelo TTS

Utilizar inicialmente como candidato:

`gemini-3.8-flash-lite-tts`

Avaliar também:

`gemini-3.8-flash-tts`

A escolha definitiva deverá considerar testes reais de:

- Naturalidade.
- Pronúncia.
- Entonação.
- Ritmo.
- Clareza.
- Latência.
- Consumo.
- Cobertura dos idiomas utilizados pelo aplicativo.

A voz feminina deverá ser fixa e consistente, escolhida entre as vozes disponibilizadas oficialmente pelo modelo.

A implementação deverá confirmar a compatibilidade do modelo com a versão do Firebase AI Logic e com a estrutura de requisição adotada.

## 7.3. Direção vocal

A voz deverá transmitir:

- Naturalidade.
- Clareza.
- Acolhimento sem exageros.
- Ritmo confortável.
- Pronúncia adequada ao idioma.
- Entonação coerente com o conteúdo.

Não utilizar alterações artificiais de pitch para tentar transformar uma voz em outra.

A identidade vocal deverá vir prioritariamente da síntese neural.

## 7.4. Preparação do texto para fala

Antes de enviar o conteúdo ao TTS:

- Remover marcações Markdown.
- Preservar o significado da mensagem.
- Converter estruturas visuais em texto falável.
- Tratar títulos e listas.
- Evitar leitura de símbolos de formatação.
- Preservar exemplos linguísticos importantes.
- Ajustar pausas entre frases.

O sanitizador de fala deverá ser independente do renderizador visual.

O texto apresentado na tela não deverá ser modificado pela preparação do áudio.

## 7.5. Processamento DSP

O processamento de áudio deverá ser mínimo e justificado por testes.

Ordem de prioridade:

1. Interpretar corretamente o formato de áudio retornado pelo serviço.
2. Converter o áudio para o formato aceito pelo mecanismo de reprodução.
3. Remover offset DC, caso identificado.
4. Aplicar normalização segura de volume.
5. Aplicar fade-in e fade-out curtos, se necessário.
6. Utilizar de-esser adaptativo somente quando houver sibilância excessiva comprovada.

Não aplicar filtros indiscriminadamente.

Não utilizar processamento que provoque voz abafada, distorcida ou perda de inteligibilidade.

Realizar comparação A/B entre áudio original e processado antes de aprovar os filtros.

## 7.6. Reprodução

Utilizar um mecanismo de reprodução adequado ao formato recebido.

O serviço deverá gerenciar:

- Preparação do áudio.
- Estado de síntese.
- Estado de reprodução.
- Interrupção.
- Liberação de recursos.
- Tratamento de erros.
- Mudanças de ciclo de vida do aplicativo.

A reprodução deverá ser exclusiva: não permitir duas respostas falando simultaneamente.

Ao iniciar a reprodução de outra resposta, interromper a anterior.

O botão deverá refletir corretamente os estados:

- Ouvir.
- Preparando áudio.
- Reproduzindo.
- Parar.
- Erro / Tentar novamente.

## 7.7. Fallback local

Se a síntese neural falhar ou não houver conexão, disponibilizar fallback utilizando uma voz feminina local do Android, quando disponível.

Regras:

- Não alterar o pitch artificialmente.
- Utilizar velocidade natural.
- Manter a reprodução sob demanda.
- Não modificar as configurações globais de TTS.
- Informar discretamente quando o fallback estiver sendo utilizado, caso isso seja relevante para o usuário.

Se não houver uma voz feminina local disponível, apresentar uma mensagem de indisponibilidade e permitir nova tentativa.

---

# 8. CUSTOS, LIMITES E SUSTENTABILIDADE

O objetivo inicial é manter a experiência acessível e utilizar as opções gratuitas disponíveis.

Entretanto, não assumir que a gratuidade é permanente ou ilimitada.

Antes da implementação, validar:

- Preços dos modelos escolhidos.
- Disponibilidade na camada gratuita.
- Limites de requisições.
- Limites de geração de áudio.
- Necessidade de plano Blaze.
- Políticas de uso dos dados.
- Condições de utilização comercial.
- Restrições de produção dos modelos em pré-lançamento.

Implementar mecanismos de proteção:

- Limite de requisições simultâneas.
- Controle contra envios duplicados.
- Limite de tamanho de entrada.
- Timeout configurável.
- Tratamento de respostas de limite excedido.
- Monitoramento de consumo.
- Possibilidade de substituir modelos sem refatorar todo o módulo.

Não prometer custo zero permanente ao usuário ou à empresa sem uma política de utilização que sustente essa promessa.

A experiência gratuita deverá ser definida com base em limites reais e verificáveis.

---

# 9. ARQUITETURA E ORGANIZAÇÃO TÉCNICA

A implementação deverá respeitar a arquitetura existente do projeto.

Evitar introduzir camadas desnecessárias ou duplicar componentes já existentes.

### Responsabilidades recomendadas

**Interface do Assistente**

- Painel expansível.
- Cabeçalho.
- Lista de mensagens.
- Barra de entrada.
- Ações das respostas.
- Estados visuais.

**Gerenciamento de estado**

- Estado da conversa.
- Estado de geração.
- Estado de áudio.
- Estado de ditado.
- Estado de expansão.

**Serviço conversacional**

- Comunicação com o modelo.
- Streaming.
- Contexto.
- Cancelamento.
- Tratamento de erros.

**Serviço de voz**

- Síntese neural.
- Preparação do texto.
- Processamento DSP.
- Reprodução.
- Fallback local.

**Persistência**

- Armazenamento local.
- Recuperação de conversas.
- Exclusão de mensagens e conversas.

### Estado do assistente

Criar ou adaptar uma estrutura equivalente a `AiChatbotUiState`, contemplando:

- Lista de mensagens.
- Identificadores únicos.
- Estado de streaming.
- Estado de envio.
- Mensagem de erro.
- Última pergunta enviada.
- Mensagem em síntese.
- Mensagem em reprodução.
- Estado de ditado.
- Estado de expansão.
- Identificação da conversa ativa.

Os estados deverão ser consistentes e não permitir transições incompatíveis.

### Concorrência

Garantir que:

- Apenas uma geração conversacional esteja ativa por vez.
- Apenas uma reprodução esteja ativa por vez.
- Cancelamentos interrompam as operações correspondentes.
- Respostas atrasadas não substituam mensagens mais recentes.
- Requisições duplicadas sejam evitadas.
- Recursos de áudio sejam liberados adequadamente.

---

# 10. PRIVACIDADE E SEGURANÇA

O assistente deverá informar de maneira clara que suas solicitações são processadas por serviços de IA externos.

Implementar ou validar:

- Proteção das chamadas utilizando os mecanismos recomendados pelo Firebase.
- Firebase App Check, quando compatível com a arquitetura.
- Ausência de chaves secretas expostas no aplicativo.
- Política de retenção de dados.
- Exclusão efetiva das conversas armazenadas.
- Tratamento de informações pessoais.
- Proteção contra requisições abusivas.

Avaliar as condições de utilização e retenção de dados do provedor, especialmente na camada gratuita.

Não armazenar áudio desnecessariamente.

O áudio temporário deverá ser descartado após a reprodução, salvo se houver uma necessidade técnica documentada.

---

# 11. TRATAMENTO DE ERROS

A experiência deverá permanecer compreensível mesmo quando serviços externos falharem.

Prever pelo menos os seguintes cenários:

| Situação | Comportamento esperado |
|---|---|
| Sem internet | Informar indisponibilidade e permitir nova tentativa |
| Erro na IA | Preservar a pergunta e oferecer regeneração |
| Limite de requisições | Informar que o limite foi atingido |
| Geração interrompida | Preservar o conteúdo recebido |
| Erro no TTS | Permitir tentar novamente |
| TTS indisponível | Tentar fallback local |
| Áudio inválido | Descartar e informar erro |
| Painel fechado | Cancelar ou liberar operações conforme a política definida |
| Aplicativo minimizado | Preservar o estado e interromper ou gerenciar o áudio corretamente |
| Envio duplicado | Impedir solicitações repetidas |

As mensagens de erro deverão ser claras e não apresentar detalhes técnicos desnecessários ao usuário.

Os detalhes técnicos deverão permanecer disponíveis nos registros de diagnóstico, sem exposição de conteúdo privado.

---

# 12. TESTES E CRITÉRIOS DE ACEITAÇÃO

A implementação não será considerada concluída apenas porque compila ou porque a interface está visualmente pronta.

Deverá passar pelos seguintes testes.

## 12.1. Interface

- Abrir o assistente pela gaveta de navegação.
- Expandir e recolher o painel.
- Testar os gestos.
- Testar o botão Voltar.
- Testar com teclado aberto.
- Testar rolagem longa.
- Testar aparelhos com telas pequenas.
- Testar fontes ampliadas.

## 12.2. Conversação

- Enviar mensagens curtas e longas.
- Testar streaming.
- Interromper geração.
- Regenerar respostas.
- Copiar mensagens.
- Manter contexto em perguntas consecutivas.
- Fechar e reabrir o aplicativo.
- Recuperar conversas.
- Verificar ausência de mensagens duplicadas.

## 12.3. Voz

- Gerar áudio de respostas curtas e longas.
- Testar português brasileiro e outros idiomas suportados.
- Verificar pronúncia.
- Avaliar naturalidade.
- Comparar áudio original e processado.
- Interromper reprodução.
- Iniciar reprodução de outra resposta.
- Testar ausência de internet.
- Testar fallback local.
- Verificar liberação de recursos.

## 12.4. Integridade do aplicativo

Testar os recursos existentes antes e depois da implementação:

- Tradutor principal.
- Modo Voz.
- Chat.
- Seletores de voz.
- Configurações.
- Permissões.
- Navegação geral.

Nenhuma funcionalidade fora do escopo poderá apresentar regressões.

---

# 13. ETAPAS DE IMPLEMENTAÇÃO

A implementação deverá acontecer em quatro fases.

## Fase 1 — Auditoria e fundação técnica

1. Analisar a estrutura atual do projeto.
2. Identificar componentes reutilizáveis.
3. Verificar compatibilidade dos modelos.
4. Validar limites e custos.
5. Definir arquitetura do módulo.
6. Implementar gerenciamento de estado.
7. Implementar serviço conversacional.
8. Testar streaming e cancelamento.

**Critério de conclusão:** serviço conversacional funcional e estável, sem alterações nas demais funcionalidades.

## Fase 2 — Interface e experiência conversacional

1. Construir painel expansível.
2. Implementar os dois estados de exibição.
3. Construir interface de mensagens.
4. Implementar formatação.
5. Construir barra de entrada.
6. Implementar ditado.
7. Implementar ações das respostas.
8. Implementar rolagem inteligente.
9. Implementar persistência local.

**Critério de conclusão:** experiência conversacional completa e funcional.

## Fase 3 — Sistema de voz neural

1. Integrar modelo TTS selecionado.
2. Definir voz feminina.
3. Implementar preparação do texto.
4. Implementar reprodução.
5. Implementar interrupção.
6. Implementar processamento DSP mínimo.
7. Implementar fallback local.
8. Realizar testes comparativos de qualidade.

**Critério de conclusão:** voz natural, inteligível, consistente e confiável.

## Fase 4 — Validação e acabamento

1. Testar diferentes aparelhos.
2. Testar cenários de falha.
3. Testar consumo de recursos.
4. Validar privacidade.
5. Corrigir problemas visuais.
6. Verificar regressões.
7. Documentar alterações.
8. Preparar versão para homologação.

**Critério de conclusão:** todas as funcionalidades aprovadas nos testes e nenhuma regressão identificada nas funcionalidades preexistentes.

---

# 14. REGRAS PARA A IA DESENVOLVEDORA

Durante a execução, seguir rigorosamente estas orientações:

1. Antes de alterar qualquer arquivo, analisar sua estrutura e suas dependências.
2. Não presumir que componentes, serviços ou permissões não existem sem verificar o projeto.
3. Reutilizar o que já funciona.
4. Não reescrever funcionalidades fora do escopo.
5. Não substituir dependências sem justificativa técnica.
6. Não utilizar modelos descontinuados.
7. Não assumir que uma API é gratuita sem verificar suas condições atuais.
8. Não implementar filtros de áudio sem comprovar sua necessidade.
9. Não deixar botões ou interações sem funcionamento real.
10. Não apresentar funcionalidades simuladas como concluídas.
11. Tratar erros e cancelamentos adequadamente.
12. Não remover código existente sem justificar a necessidade.
13. Executar os testes disponíveis após cada etapa.
14. Informar os arquivos modificados e as decisões técnicas relevantes.
15. Se encontrar uma incompatibilidade que exija mudança de escopo, interromper a decisão e apresentar a justificativa antes de prosseguir.

A implementação deverá ser incremental, verificável e segura.

---

# 15. RESULTADO FINAL ESPERADO

Ao concluir o projeto, o V Fluent Voice deverá possuir um Assistente de IA com:

- Interface conversacional premium.
- Painel inferior expansível para tela inteira.
- Respostas naturais e bem formatadas.
- Streaming de mensagens.
- Histórico persistente.
- Continuidade contextual.
- Ditado por voz.
- Reprodução de respostas sob demanda.
- Voz feminina neural exclusiva.
- Processamento de áudio controlado.
- Fallback local.
- Tratamento de erros.
- Proteção de recursos e dados.
- Integração independente com as funcionalidades existentes.

O resultado deverá transmitir a sensação de um produto cuidadosamente desenvolvido, no qual cada interação possui propósito e funciona de maneira consistente.

## DIRETRIZ FINAL DO PROJETO

**A prioridade não é adicionar o maior número possível de recursos. É entregar uma experiência conversacional excepcional, natural, confiável e coerente com a identidade do V Fluent Voice.**

Preservar o que já funciona, simplificar o que for desnecessariamente complexo e priorizar a qualidade real da experiência do usuário.

O Assistente de IA deverá parecer parte nativa do V Fluent Voice, e não um recurso externo simplesmente incorporado ao aplicativo.
