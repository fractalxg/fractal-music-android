# Fractal Music

Acompanhe o que você ouve no Android, importe seu histórico do Last.fm e descubra como seus hábitos musicais mudam ao longo do tempo. O Fractal Music registra as escutas no aparelho e calcula as estatísticas localmente. Você pode começar sem conta, assinatura ou chave de API.

**Android 8.0 ou superior** · [Baixar o APK mais recente](https://github.com/fractalxg/fractal-music-android/releases/latest) · [Notas da v1.0.9](https://github.com/fractalxg/fractal-music-android/releases/tag/v1.0.9) · [Testes no GitHub Actions](https://github.com/fractalxg/fractal-music-android/actions)

[Funções por aba](#onde-encontrar-cada-função) · [Backup](#importação-e-backup) · [Privacidade](#privacidade-e-serviços-online) · [Tecnologias](#tecnologias) · [Testes](#testes-automatizados)

## Como começar

1. Abra a página da versão mais recente, baixe o arquivo `.apk` e confirme a instalação no Android.
2. Para registrar novas músicas, abra **Ajustes → Registro automático**. Habilite os players que usa e toque em **Acesso às notificações** para autorizar o Fractal Music.
3. Se já usa o Last.fm, toque em **Importar JSON do Last.fm** e selecione o arquivo no celular. Essa etapa é opcional.
4. Abra **Início**. O filtro inicial mostra as últimas **24 h**. Se importou escutas antigas, selecione **Tudo** para conferir a biblioteca completa.

O registro local funciona com **YouTube Music, Spotify, YouTube, Poweramp e VLC** quando o player disponibiliza os dados da faixa ao Android. O app não envia os novos registros ao Last.fm.

## Onde encontrar cada função

| Aba | O que você encontra |
| --- | --- |
| **Início** | Total de reproduções e artistas, resumo **Seu ritmo**, mosaico de capas, gráfico de atividade, **Descobrir** e **Retrospectiva**. |
| **Rankings** | Artistas, músicas, álbuns e gêneros mais ouvidos. Em **Gêneros**, acompanhe as classificações e use **Editar gêneros** para corrigi-las. |
| **Análises** | Comparação de períodos, altas e quedas, descobertas, retornos, diversidade, recordes, calendários, horários e evolução dos gêneros. |
| **Histórico** | Reproduções em ordem cronológica inversa, com data e hora. Toque em uma faixa para abrir o perfil. |
| **Ajustes** | Diagnóstico, imagens, consultas em segundo plano, importação, backups, players, personalização e atualizações. |

### Tocando agora e registro de escutas

O cartão **Tocando agora** permanece visível nas cinco abas durante a reprodução. Mostra player, música, artista, capa disponível, tempo acompanhado e situação do registro. A barra mede o progresso até o *scrobble*, que é o registro de uma escuta.

- A faixa precisa ter título, artista e duração superior a 30 segundos.
- A meta é **metade da duração ou quatro minutos**, o que ocorrer primeiro. Uma música de quatro minutos atinge a meta após dois minutos ouvidos.
- Pausas e saltos na faixa não acrescentam tempo ouvido. A confirmação aparece depois que o app grava a escuta no aparelho.
- O tempo acompanhado é aproximado. O Android pode interromper o serviço e alguns players podem omitir dados da faixa.

O acesso às notificações é uma permissão ampla do Android. O app usa essa autorização para consultar as sessões de mídia dos players habilitados, sem ler mensagens.

### Períodos e interpretação dos números

O filtro é compartilhado entre **Início**, **Rankings**, **Análises** e **Histórico**. Deslize a linha de filtros para ver todas as opções.

| Período | Como funciona |
| --- | --- |
| **24 h** | Janela móvel, recalculada a cada 30 segundos e comparada às 24 horas anteriores. |
| **7, 30, 90, 180 ou 365 dias** | Dias do calendário local, incluindo hoje. A comparação usa o mesmo número de dias imediatamente anteriores. |
| **Personalizar** | Escolha a primeira e a última data. As duas entram na contagem. Para ver um dia específico, escolha a mesma data duas vezes. |
| **Tudo** | Histórico completo, sem comparação com um período anterior ou lista de novas descobertas. |

**Seu ritmo** mostra músicas e álbuns distintos, média diária, sequência, tempo estimado e dias ativos. A média inclui dias sem escutas. O tempo estimado soma a duração integral informada pelo player e usa 3min30 quando ela é desconhecida. Uma faixa registrada pode ter sido ouvida apenas em parte.

O **mosaico de capas** agrupa imagens iguais e ordena as capas disponíveis pelo número de reproduções no período. Empates usam a escuta mais recente e depois a URL. Toque numa capa para abrir o álbum ou a faixa. Novas escutas e imagens recuperadas podem alterar a ordem.

Em **Ajustes → Personalizar início → Configurar mural**, defina de 1 a 5 linhas, de 1 a 8 colunas e o limite total de capas. Deixe o limite vazio para incluir todas. O padrão usa quatro colunas e até três linhas. Com quatro capas disponíveis, o mural mostra uma linha. A segunda aparece com oito capas e a terceira com doze. Deslize para ver as demais. Um indicador animado acompanha cada imagem em carregamento.

### Compartilhar o resumo do Início

Toque no ícone de compartilhamento dentro do cartão de período. A prévia reúne o período, o total de reproduções, a quantidade de artistas e as capas da área visível do mural. Para uma composição com 15 capas, configure 5 colunas, até 3 linhas e limite de pelo menos 15. O período precisa ter 15 imagens distintas disponíveis.

Escolha **Original** para manter a proporção do cartão com as capas ou **Celular**, **Computador** ou **Feed** para reorganizar as capas de ponta a ponta. O período fica no topo. As imagens recebem um recorte central proporcional para preencher o espaço restante. Se **Seu ritmo** estiver ativo no Início, suas estatísticas também entram no PNG. Se o mural estiver desativado ou não houver capas, só o resumo será exportado. O envio exige selecionar um destino no menu do Android.

### Análises e recordes

- **Seu período em resumo** mostra a variação do total de escutas e a hora de pico. A diversidade indica a chance de duas reproduções distintas, sorteadas no período, serem de artistas diferentes.
- **O que mudou** destaca até três artistas ou músicas em alta e em queda pela diferença no número de reproduções. Uma descoberta é a primeira aparição no histórico salvo.
- **Voltou a ouvir** identifica músicas que reapareceram depois de pelo menos 30 dias completos. Para cada faixa, vale a maior pausa encerrada no período.
- **Recordes e horários** mostram o dia de pico, a maior sequência, o calendário semanal e mensal e o mapa de calor por dia da semana e hora. Toque nas datas e colunas para ver as contagens.
- **Evolução** permite alternar entre meses e anos. A evolução por gênero acompanha os dez principais gêneros por hora, dia ou mês. Os percentuais consideram apenas as escutas classificadas.

### Busca e perfis

A lupa encontra artistas, músicas e álbuns com ou sem acentos. **A busca e os perfis usam todo o histórico**, mesmo quando você abre um resultado a partir de um ranking filtrado.

Cada perfil mostra posição no ranking geral, primeira e última escuta, recorde diário, dias ativos e evolução mensal ou anual. Empates compartilham a posição. Álbuns e músicas exibem sua participação nas escutas do artista.

No perfil do artista, veja as faixas mais ouvidas, a discografia presente na biblioteca e até cinco artistas do mesmo gênero principal. Use **Escolher foto** para salvar uma imagem local ou **Buscar foto** para procurar uma imagem online. Em **Sobre o artista → Buscar biografia**, consulte um trecho da Wikipédia em português. Quando disponível, o trecho fica salvo para leitura offline, com links para o artigo, autores e licença.

### Descobrir e Retrospectiva

**Início → Descobrir** sugere artistas da biblioteca com base nos gêneros do período, álbuns para revisitar e faixas que você não ouve há pelo menos 90 dias. Os cards mostram o retrato do artista ou uma capa disponível, com acesso ao perfil dos itens da biblioteca. Há uma seleção offline para alguns estilos. **Buscar sugestões** consulta o MusicBrainz pelo gênero escolhido e procura artistas e álbuns fora da biblioteca. Os atalhos abrem buscas no Spotify, YouTube Music ou Deezer.

**Início → Retrospectiva** tem seus próprios controles de semana, mês e ano. A semana começa na segunda-feira. Use **Anterior** para rever períodos passados e **Reproduzir** para iniciar a apresentação animada. A paleta e os grafismos seguem o gênero mais ouvido do período. Capas e textos entram em sequência e ficam estáticos. Por padrão, os cards exibem um mosaico de até oito capas do período, fotos de artistas e capas dos destaques. Há murais separados para álbuns e para singles e faixas sem álbum quando existem registros dessas categorias. O PNG inclui as imagens visíveis, inclusive fotos escolhidas manualmente. Confira o card antes de compartilhar. A apresentação mostra destaques, um perfil musical baseado nas repetições e na concentração das escutas e uma comparação com o ano anterior. Em **Configurar retrospectiva**, escolha linhas, colunas e limite de capas separadamente do Início. Quando houver várias páginas, use as setas do mural antes de compartilhar.

**Compartilhar card** abre uma prévia do PNG com três opções. O app lembra a última escolha e envia ao menu do Android somente a página visível.

| Formato | Resolução | Uso sugerido |
| --- | --- | --- |
| Vertical 9:16 | 1080 × 1920 | Celular e Stories |
| Horizontal 16:9 | 1920 × 1080 | Computador e X |
| Retrato 4:5 | 1080 × 1350 | Feed |

### Personalização e widgets

Em **Ajustes → Personalizar início**, escolha quais seções exibir e se o cartão do player deve usar cores extraídas da capa. Para adicionar widgets, abra o seletor de widgets da tela inicial do Android e procure **Fractal**.

- **Hoje** mostra o total de reproduções desde a meia-noite local.
- **Última música** mostra a faixa e o artista do registro mais recente.

O Android pode adiar a atualização dos widgets.

## Importação e backup

| Objetivo | Caminho em Ajustes | Resultado |
| --- | --- | --- |
| Trazer o histórico do Last.fm | **Importar JSON do Last.fm** | Adiciona as escutas válidas e ignora registros duplicados. |
| Fazer uma cópia manual | **Salvar backup** | Grava o histórico e os gêneros em um JSON do Fractal Music. |
| Agendar uma cópia | **Backup diário → Escolher arquivo e ativar** | Atualiza o mesmo arquivo quando o agendamento e a bateria permitirem. Desativar mantém a última cópia. |
| Recuperar uma cópia | **Restaurar** | Acrescenta registros ausentes e preenche gêneros em branco. Aceita backups de versões anteriores. |

O importador do Last.fm aceita uma lista de páginas com `track` ou um objeto com `recenttracks.track`. Cada escuta precisa de artista, título e horário em `date.uts`. Extraia o ZIP antes de selecionar o JSON. O app ignora itens ainda em reprodução. A combinação de segundo UTC, artista, título e álbum identifica duplicatas. Faixas sem álbum ficam fora do ranking de álbuns. CSV ainda não é aceito.

> **Proteja seu histórico.** Desinstalar o app ou limpar os dados remove a biblioteca local. Os backups são arquivos **sem senha**. Escolha uma pasta privada e mantenha uma cópia manual independente antes de trocar de aparelho. Fotos personalizadas, escolhas de retratos, players habilitados e permissões do Android ficam fora do backup.

## Privacidade e serviços online

O registro de escutas, os rankings e as análises funcionam localmente. O app consulta serviços externos para complementar a biblioteca e buscar atualizações.

| Serviço | Uso |
| --- | --- |
| Last.fm | Carrega as capas pelos links disponíveis no JSON importado. |
| [MusicBrainz](https://musicbrainz.org/doc/Genre) | Consulta nomes ou identificadores de artistas, gêneros e títulos de álbuns ou faixas sem capa. A busca de novidades usa o gênero selecionado. |
| Cover Art Archive | Fornece a capa frontal quando existe uma correspondência única. Para faixas sem álbum, o app procura um single pelo título. |
| iTunes Search e Deezer | Alternativas para capas ausentes ou com falha. Recebem artista e título. O app compara os dados antes de usar a imagem. |
| Wikidata e Wikimedia Commons | Localizam fotos de artistas e seus créditos. O Wikidata também fornece o vínculo para a biografia. |
| Wikipédia em português | Fornece o trecho biográfico sob demanda. |
| GitHub Releases | Informa a versão publicada e hospeda o APK assinado. |

A fila salva identificadores ou links. O app carrega as imagens online sob demanda e usa cache em memória. Após fechar o processo ou liberar memória, poderá ser necessário transferir a imagem de novo. Fotos escolhidas manualmente continuam salvas no aparelho.

As consultas de metadados não enviam horários nem contagens de escutas. Em **Ajustes**, você pode desligar **Carregar imagens online** e pausar **Pesquisa em segundo plano** separadamente.

A pesquisa em segundo plano vem ativada e usa o WorkManager do Android quando há rede. As filas priorizam registros locais recentes e reaproveitam resultados. Cada lote processa até 24 artistas ou 24 capas. O app consulta até seis títulos por vez e baixa até três capas simultaneamente. O gênero principal vem da classificação com mais votos positivos ou da sua edição manual.

## Diagnóstico e atualizações

Em **Ajustes → Diagnóstico**, confira permissões, players habilitados, sessão de mídia, último registro, filas, falhas recentes, atualização e backup diário. O painel usa dados locais. Uma falha antiga pode já ter sido resolvida.

| Se acontecer isto | O que verificar |
| --- | --- |
| A biblioteca parece vazia após importar | Selecione **Tudo** e confira se usou o importador do Last.fm ou a restauração de backup correspondente ao arquivo. |
| Uma faixa não foi registrada | Confira o player, a permissão de notificações, a duração e a meta no cartão **Tocando agora**. |
| Capas ou gêneros continuam pendentes | Confira a conexão e as opções de pesquisa em **Ajustes**. Use **Verificar pendências** para repetir buscas sem resultado. A economia de bateria e a disponibilidade dos serviços podem atrasar a fila. |

Na versão de produção, o app consulta o GitHub ao abrir. Você também pode usar **Ajustes → Verificar atualizações**. Quando houver uma versão nova, toque em **Atualizar** no rodapé. O app baixa e verifica o APK. O Android pode solicitar autorização para instalar aplicativos dessa fonte e exige confirmação da instalação.

## Tecnologias

O Fractal Music é um app Android nativo. O próprio aparelho mantém o banco, registra as escutas e calcula as estatísticas. A instalação não exige servidor próprio. As versões abaixo correspondem à [configuração do módulo Android](app/build.gradle.kts) na v1.0.9.

| Área | Tecnologia | Uso no app |
| --- | --- | --- |
| Linguagem e compilação | Kotlin 2.0.21, JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3 | Compilação do APK para Android 8.0 ou superior (API 26), com SDK de compilação e destino 35. |
| Interface | Jetpack Compose, Activity Compose 1.9.3, Material 3 1.3.1 | Abas, filtros, cartões e diálogos. Os gráficos usam componentes do Compose e desenho com Canvas. |
| Registro de escutas | NotificationListenerService, MediaSessionManager e PlaybackState | Acesso às sessões autorizadas, identificação do player e acompanhamento do tempo de reprodução. |
| Armazenamento | Room 2.6.1 sobre SQLite, KAPT e SharedPreferences | Histórico com migração entre versões e prevenção de duplicatas. Preferências, gêneros e resultados de pesquisas ficam em armazenamento local. |
| Processamento assíncrono | Kotlin Coroutines, Flow e StateFlow | Atualização da interface conforme mudam o histórico e a sessão de mídia. Consultas de rede e cálculos em segundo plano. |
| Tarefas agendadas | WorkManager 2.9.1 | Filas de artistas e capas, novas tentativas e backup diário. |
| Rede e arquivos | HttpsURLConnection, Gson 2.11.0 e seletor de documentos do Android | Consultas HTTPS, leitura incremental do JSON do Last.fm, exportação e restauração de backups. |
| Imagens e compartilhamento | Coil 2.7.0, Bitmap, Canvas e FileProvider | Carregamento e cache de capas e fotos, criação de cards em PNG e compartilhamento pelo Android. |
| Widgets | AppWidgetProvider e RemoteViews | Exibição do total de hoje e da última música na tela inicial do Android. |
| Testes | JUnit 4.13.2, Robolectric 4.14.1, Compose UI Test 1.7.5 e AndroidJUnitRunner | Testes locais de regras e interface, além de navegação instrumentada no emulador. |
| Distribuição | GitHub Actions, GitHub Releases, zipalign e apksigner | Automação dos testes, alinhamento e assinatura do APK, conferência do certificado e publicação. |

### Como uma escuta vira estatística

1. [Listener.kt](app/src/main/java/Listener.kt) acompanha o player habilitado. [Tracker.kt](app/src/main/java/Tracker.kt) calcula o tempo ouvido e decide quando registrar a faixa.
2. [History.kt](app/src/main/java/History.kt) grava os registros locais e importados no mesmo banco. A interface observa as mudanças por meio de um fluxo de dados do Room.
3. [Stats.kt](app/src/main/java/Stats.kt) aplica o período escolhido. [Insights.kt](app/src/main/java/Insights.kt) compara as escutas com o período anterior e identifica descobertas e retornos.
4. [Metadata.kt](app/src/main/java/Metadata.kt) e [Covers.kt](app/src/main/java/Covers.kt) completam as informações quando há rede. A escuta já fica disponível no histórico enquanto essas buscas acontecem.

## Desenvolvimento

JDK 17, SDK 35 e Build Tools 35.0.0. Execute `./gradlew :app:testDebugUnitTest :app:assembleDebug`. A variante debug usa pacote separado e não recebe atualizações de produção.

Para testar uma exportação local, defina `HISTORY_SAMPLE` com o caminho absoluto e `EXPECTED_COUNT` com o número esperado de registros únicos. Mantenha arquivos pessoais fora do Git.

## Publicação

Tags `vMAJOR.MINOR.PATCH` disparam o GitHub Actions. Use valores de 0 a 999 para os componentes minor e patch. O código é major × 1000000 + minor × 1000 + patch. Sempre aumente a versão. O workflow exige `ANDROID_KEYSTORE_B64` e `ANDROID_STORE_PASSWORD` nos secrets do repositório e confere a impressão digital pública antes de publicar. Preserve a chave e o identificador do pacote.

## Testes automatizados

O [workflow de qualidade](.github/workflows/quality.yml) roda em pull requests para `main`, por execução manual e antes da publicação de uma versão. O [workflow de publicação](.github/workflows/android-release.yml) só prossegue após a aprovação dessa etapa.

- A suíte JVM inclui testes de importação, migração, backup, registro, interface e um cenário de estresse com 100 mil reproduções sintéticas.
- A instrumentação usa um emulador Android 14 com pacote debug vazio. Ela testa a navegação e registra tempo de abertura, tempo até o conteúdo, memória PSS e capturas de nove telas.
- O teste rejeita capturas sem contraste. A revisão detalhada do layout é manual. As métricas de desempenho ainda não têm limites de regressão calibrados.

Baixe o artefato `qualidade-android-*` na execução do GitHub Actions em até 14 dias. Para reproduzir a etapa instrumentada, use um emulador descartável vazio e execute os comandos abaixo. Descarte o emulador antes de repetir.

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
bash ci/device.sh
```

[Guia reutilizável de qualidade para aplicativos Android](docs/GUIA-QUALIDADE-ANDROID.md)
