# Fractal Music

Histórico musical local para Android 8 ou superior. Versão experimental.

1. Instale o APK assinado em [Releases](https://github.com/fractalxg/fractal-music-android/releases/latest).
2. Use **Importar JSON do Last.fm** para abrir a exportação em lista de páginas com `track` e `date.uts`. A leitura ignora itens em reprodução. O banco identifica cada registro pela combinação de segundo UTC, artista, título e álbum.
3. Selecione o período e veja os rankings. Os créditos são preservados e álbuns vazios ficam fora do ranking de álbuns.
4. Em **Configurações**, habilite os players desejados e conceda acesso às notificações. A permissão é ampla. O serviço consulta as sessões de mídia do Android, sem ler mensagens. O registro exige título, artista e duração superior a 30 segundos. O tempo acompanhado é aproximado e a captura pode falhar se o sistema encerrar o serviço.
5. Na versão de produção, procure atualizações no rodapé ou nas configurações. O instalador do Android exige confirmação.

O histórico fica no aparelho. Guarde a exportação original. Desinstalar ou limpar os dados remove a biblioteca, incluindo os registros novos. Ainda não há backup integrado ou importação CSV.

## Tocando agora

O cartão mostra o player, a faixa e o tempo acompanhado. A barra indica o progresso até o registro, não a posição da faixa. A meta é metade da duração ou quatro minutos, o que ocorrer primeiro. O serviço verifica a sessão a cada segundo. Pausas e espera por dados não somam tempo. A confirmação aparece após a gravação local.

## Gêneros

Em **Gêneros → Buscar gêneros**, o app consulta o MusicBrainz por identificador dos artistas do período, começando pelos mais ouvidos. Mantenha a aba aberta durante a busca. Você pode interromper e continuar depois. O app guarda o resultado localmente por nome de artista. Nomes sem identificador ou com identificadores conflitantes precisam de classificação manual em **Editar**. Apague o campo e salve para permitir nova consulta.

Cada reprodução conta uma vez para o gênero com mais votos positivos do artista ou para sua escolha manual. Os percentuais consideram só reproduções classificadas. Dados de gêneros do [MusicBrainz](https://musicbrainz.org/doc/Genre).

## Desenvolvimento

JDK 17, SDK 35 e Build Tools 35.0.0. Execute `./gradlew :app:testDebugUnitTest :app:assembleDebug`. A variante debug usa pacote separado e não recebe atualizações de produção.

Para testar uma exportação local, defina HISTORY_SAMPLE com o caminho absoluto e EXPECTED_COUNT com o número esperado de registros únicos. Mantenha arquivos pessoais fora do Git.

## Publicação

Tags vMAJOR.MINOR.PATCH disparam o GitHub Actions. Use minor e patch de 0 a 999. O código é major × 1000000 + minor × 1000 + patch. Sempre aumente a versão. O workflow exige ANDROID_KEYSTORE_B64 e ANDROID_STORE_PASSWORD nos secrets do repositório e confere a impressão digital pública antes de publicar. Preserve a chave e o identificador do pacote.
