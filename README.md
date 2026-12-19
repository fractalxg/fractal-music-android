# Fractal Music

Histórico musical local para Android 8 ou superior. Versão experimental.

1. Instale o APK assinado em [Releases](https://github.com/fractalxg/fractal-music-android/releases/latest).
2. Use **Importar JSON do Last.fm** para abrir a exportação em lista de páginas com `track` e `date.uts`. A leitura ignora itens em reprodução. O banco identifica cada registro pela combinação de segundo UTC, artista, título e álbum.
3. Selecione o período e veja os rankings. Os créditos são preservados e álbuns vazios ficam fora do ranking de álbuns.
4. Em **Ajustes**, habilite os players desejados e conceda acesso às notificações. A permissão é ampla. O serviço consulta as sessões de mídia do Android, sem ler mensagens. O registro exige título, artista e duração superior a 30 segundos. O tempo acompanhado é aproximado e a captura pode falhar se o sistema encerrar o serviço.
5. Na versão de produção, procure atualizações no rodapé ou nas configurações. O instalador do Android exige confirmação.

O histórico fica no aparelho. Guarde a exportação original. Desinstalar ou limpar os dados remove a biblioteca, incluindo os registros novos. Faça backups regulares. A importação CSV ainda não está disponível.

## Painel e análises

Use o filtro de dias no topo para mudar o intervalo em todas as abas. O filtro inicial **24 h** conta as últimas 24 horas corridas e compara com as 24 horas anteriores. Ela é recalculada a cada 30 segundos. Os demais períodos em dias seguem o fuso local e incluem hoje. A comparação usa o mesmo número de dias imediatamente anteriores. A média inclui os dias sem escutas. O tempo estimado usa 3min30 por registro e não mede a duração real.

Na aba **Análises**, o resumo mostra a variação de reproduções e a hora mais ouvida. A diversidade estima a probabilidade de duas reproduções distintas serem de artistas diferentes. Os destaques mostram até três artistas ou faixas por categoria, com altas e quedas pela diferença de reproduções. As descobertas consideram a primeira ocorrência no histórico local. Retornos destacam a maior pausa de pelo menos 30 dias completos antes de uma nova escuta no período. **Tudo** dispensa comparação e descobertas. Os cálculos são locais.

Abaixo de **Seu ritmo**, deslize horizontalmente para ver as capas disponíveis do período, ordenadas por reproduções e sem repetir imagens. Empates usam a última reprodução e depois a URL. Falhas temporárias de imagem preservam a posição. Novas capas e reproduções podem mudar a ordem. Toque numa capa para abrir o álbum ou a faixa. Essa seção depende das imagens online e aparece quando há capas disponíveis.

Toque nas barras diárias, nas datas do calendário e nas colunas do mapa de calor para ver contagens. Em Análises, alterne entre meses e anos e arraste o controle do gráfico. O gráfico de gêneros considera só as reproduções classificadas.

## Pesquisa e imagens

Use a lupa para buscar artistas, músicas e álbuns em todo o histórico, com ou sem acentos. Toque em um resultado, posição do ranking ou registro do histórico para ver primeira e última escuta, evolução e itens relacionados. Os detalhes usam a biblioteca completa mesmo se o ranking estiver filtrado.

As capas do Last.fm já disponíveis têm prioridade. Quando faltam, o app pesquisa o nome do artista e o título do álbum no MusicBrainz. Para faixas sem álbum, usa o título da música e procura um single. Se houver uma correspondência única, o app tenta carregar a capa frontal do Cover Art Archive. Não envia horários ou contagens. As imagens encontradas entram no mosaico e na biblioteca sem alterar as reproduções.

A fila de capas trabalha em lotes de até 24, com até seis títulos por consulta e três downloads simultâneos, com prioridade para scrobbles locais recentes. Para repetir buscas sem resultado, use **Verificar pendências**. Os identificadores das capas recuperadas ficam no aparelho e podem ser consultados novamente após restaurar um backup.

Em **Ajustes → Carregar imagens online** você pode desativar as requisições de imagem. Na página do artista, **Buscar foto** consulta MusicBrainz pelo identificador do artista e procura uma imagem no Wikidata e Wikimedia Commons. Consulte os créditos e a licença na página de origem. Se o identificador estiver ausente ou for ambíguo, use **Escolher foto**. A cópia fica no armazenamento privado do app. As fotos personalizadas e as escolhas de retratos não são incluídas no backup JSON.

## Backup manual

Em **Ajustes → Salvar backup**, escolha uma pasta segura. O arquivo JSON contém o histórico, inclusive registros locais, e os gêneros. Não tem senha. Guarde uma cópia fora do celular. Em **Ajustes → Restaurar**, selecione o backup do Fractal Music. A restauração acrescenta registros ausentes e preenche gêneros em branco. Os players habilitados e as permissões do Android ficam de fora. Use o botão de importação do Last.fm apenas para exportações do Last.fm.

## Tocando agora

O cartão fica fixo nas cinco abas, mesmo durante a rolagem. Há uma única apresentação em todas as abas. Ele mostra o player, a faixa e o tempo acompanhado. A barra indica o progresso até o registro, não a posição da faixa. A meta é metade da duração ou quatro minutos, o que ocorrer primeiro. O serviço verifica a sessão a cada segundo. Pausas e espera por dados não somam tempo. A confirmação aparece após a gravação local.

## Pesquisa em segundo plano

A atualização automática é ativada por padrão. Você pode pausar, retomar ou verificar pendências em **Ajustes**, onde aparecem as fontes e o progresso de cada lote. O histórico é salvo localmente mesmo sem internet. O WorkManager do Android executa a pesquisa quando há rede, em lotes de até 24 artistas, sem exigir que a aba continue aberta. A economia de bateria, restrições de dados e indisponibilidade do serviço podem adiar o processamento. Se você forçar a parada do aplicativo, abra-o de novo para retomar.

A fila considera a biblioteca inteira, prioriza artistas de scrobbles locais recentes e reaproveita resultados anteriores. O MusicBrainz recebe o identificador do artista ou seu nome quando falta o identificador. A busca por nome exige um único resultado exato entre os retornados, com pontuação mínima de 95. O histórico de reproduções e os horários não são enviados. Com imagens online habilitadas, o app usa links públicos do Wikidata para localizar e carregar fotos no Wikimedia Commons. Quando a busca for inconclusiva, use **Editar gêneros** ou escolha uma foto na página do artista. Edições manuais são preservadas.

Cada reprodução conta uma vez para o gênero com mais votos positivos do artista ou para sua escolha manual. Os percentuais consideram só reproduções classificadas. Dados de gêneros do [MusicBrainz](https://musicbrainz.org/doc/Genre).

## Desenvolvimento

JDK 17, SDK 35 e Build Tools 35.0.0. Execute `./gradlew :app:testDebugUnitTest :app:assembleDebug`. A variante debug usa pacote separado e não recebe atualizações de produção.

Para testar uma exportação local, defina HISTORY_SAMPLE com o caminho absoluto e EXPECTED_COUNT com o número esperado de registros únicos. Mantenha arquivos pessoais fora do Git.

## Publicação

Tags vMAJOR.MINOR.PATCH disparam o GitHub Actions. Use minor e patch de 0 a 999. O código é major × 1000000 + minor × 1000 + patch. Sempre aumente a versão. O workflow exige ANDROID_KEYSTORE_B64 e ANDROID_STORE_PASSWORD nos secrets do repositório e confere a impressão digital pública antes de publicar. Preserve a chave e o identificador do pacote.

## Perfis musicais

Toque em um artista, álbum ou música para consultar a posição no histórico completo, o recorde diário, a primeira e a última escuta e a evolução mensal ou anual. Empates compartilham a posição. Álbuns e faixas mostram a parcela das reproduções do artista. A discografia e as favoritas usam as suas reproduções. Os artistas relacionados são os cinco mais ouvidos da biblioteca com o mesmo gênero principal salvo.

Em **Sobre o artista**, toque em **Buscar biografia**. O app usa o nome ou identificador do artista no MusicBrainz e o vínculo do Wikidata para encontrar o artigo na Wikipédia em português. O trecho fica no aparelho para consultas offline, com links para o artigo, os autores e a licença CC BY-SA 4.0. A busca é opcional e depende de um vínculo disponível.
