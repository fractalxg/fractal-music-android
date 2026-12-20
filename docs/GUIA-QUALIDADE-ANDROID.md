# Guia reutilizável de qualidade para aplicativos Android

Use este arquivo como roteiro de implementação, revisão ou pedido para um assistente de programação. Os exemplos usam Kotlin, Gradle, AndroidX e GitHub Actions. As verificações também servem para apps com Views, Flutter ou React Native, adaptando o driver de interface e o comando de compilação.

## 1. Preencha antes de começar

| Decisão | Valor para o projeto |
|---|---|
| Módulo, variante e pacote de teste | `:app`, `debug`, `com.exemplo.app.debug` |
| Android mínimo, mais usado e mais novo suportado | Definir com base no público |
| Três fluxos críticos | Abrir, criar registro, salvar e reabrir |
| Tela pronta | Um elemento que só aparece após carregar os dados |
| Dados de teste | Conjunto sintético pequeno e outro de 100 mil itens |
| Dados proibidos nos artefatos | Nomes reais, credenciais, tokens, conteúdo pessoal e URLs privadas |
| Referência de desempenho | Mediana das primeiras cinco execuções válidas no mesmo ambiente |
| Responsável pela publicação | Pessoa ou ambiente protegido que pode assinar |

Identifique os arquivos de configuração existentes e preserve o fluxo de distribuição já adotado. Defina uma variante com pacote próprio e sem credenciais de produção. Para testes de migração use um banco sintético gerado pela versão anterior.

## 2. Monte a pirâmide de testes

| Camada | O que testar | Onde executar |
|---|---|---|
| Unidade | Regras, erros, limites, ordenação, datas e duplicatas | JVM, em cada alteração |
| Integração | Banco, migração, cache, permissões e tarefas agendadas | JVM com Robolectric ou Android |
| Interface | Navegação, carregamento, estado vazio, erro e recuperação | Emulador descartável |
| Visual | Cortes, sobreposição, contraste, rotação e fonte grande | Imagens por configuração |
| Desempenho | Inicialização, rolagem, tempo até o conteúdo e memória | Ambiente controlado |
| Estresse | Dados volumosos e repetição de operações | JVM e dispositivo de referência |
| Campo | Bateria, fabricante, bloqueio de tela e serviços reais | Aparelho físico antes de grandes lançamentos |

Para cada teste, prepare dados isolados, execute uma ação e compare um resultado observável com um valor previamente calculado. Use relógio e fuso fixos. Simule respostas HTTP de sucesso, timeout, 429 e 503. Confira o comportamento após retomar uma operação interrompida.

## 3. Configure o projeto

Estrutura sugerida para um módulo Android.

```text
app/src/test/java/                 regras e integração local
app/src/androidTest/java/          interface no Android
ci/                               scripts auxiliares
.github/workflows/quality.yml      validação sem segredos
.github/workflows/release.yml      publicação condicionada
docs/                             instruções de execução e triagem
```

Exemplo de configuração em `app/build.gradle.kts`. Verifique a compatibilidade com seu Android Gradle Plugin, Kotlin e BOM do Compose. As versões abaixo são exemplos de uma configuração funcional.

```kotlin
android {
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.7.5")
}
```

Para Views, use Espresso. Para Flutter, use `flutter test` e `integration_test`. Para React Native, combine testes de componentes e um driver de ponta a ponta, como Maestro.

### Teste mínimo de interface em Compose

Substitua a atividade e os textos pelos do seu aplicativo. Prefira identificadores estáveis como `Modifier.testTag` e `onNodeWithTag` quando houver traduções. Em `androidTest`, importe a atividade do pacote do código-fonte.

```kotlin
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun opensSettings() {
        ui.onNodeWithText("Ajustes").performClick()
        ui.waitUntil(10_000) {
            ui.onAllNodesWithText("Preferências").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Preferências").assertIsDisplayed()
    }
}
```

Execute em um emulador descartável, sem conta pessoal. Evite esperas fixas. Se o elemento fica fora da área visível, role até ele antes da asserção. Garanta que o teste falhe se o destino estiver incorreto.

## 4. Automatize no GitHub Actions

Salve o exemplo em `.github/workflows/quality.yml`. Ele usa o Gradle Wrapper do repositório, JDK 17 e um emulador x86_64. Confira se o runner Linux oferece KVM. Revise as ações de terceiros e fixe revisões por SHA em ambientes sensíveis.

```yaml
name: Qualidade Android
on:
  pull_request:
  workflow_dispatch:
  workflow_call:
permissions:
  contents: read
jobs:
  android:
    runs-on: ubuntu-latest
    timeout-minutes: 35
    steps:
      - uses: actions/checkout@v4
        with:
          persist-credentials: false
      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 17
      - uses: gradle/actions/setup-gradle@v4
      - run: ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
      - name: KVM em runner hospedado descartável
        run: sudo chmod 666 /dev/kvm
      - uses: reactivecircus/android-emulator-runner@v2
        with:
          api-level: 34
          arch: x86_64
          profile: pixel_4
          disable-animations: true
          script: ./gradlew :app:connectedDebugAndroidTest
      - name: Conferir se a instrumentação executou testes
        run: |
          python3 - <<'PY'
          import pathlib, xml.etree.ElementTree as ET
          files = pathlib.Path('app/build/outputs/androidTest-results').rglob('*.xml')
          cases = [c for f in files for c in ET.parse(f).iter('testcase')]
          assert any(c.find('skipped') is None for c in cases), 'Nenhum teste executado'
          PY
      - uses: actions/upload-artifact@v4
        if: always()
        with:
          name: qualidade-${{ github.run_attempt }}
          retention-days: 14
          path: |
            app/build/reports/tests/
            app/build/reports/androidTests/
            app/build/test-results/
            app/build/outputs/androidTest-results/
            evidence/
```

No workflow de publicação, inclua estes jobs em `jobs`. Mantenha os passos existentes de compilação, assinatura e publicação no lugar indicado. Restrinja o evento de publicação às tags autorizadas. Nunca forneça chaves ao job de teste de contribuições externas.

```yaml
jobs:
  quality:
    uses: ./.github/workflows/quality.yml
  release:
    needs: quality
    if: startsWith(github.ref, 'refs/tags/v')
    runs-on: ubuntu-latest
    permissions:
      contents: write
    steps:
      - uses: actions/checkout@v4
      # Adicione aqui a compilação, assinatura, verificação e publicação.
```

Configure a proteção do ramo principal para exigir o job de qualidade se também quiser impedir a integração de alterações reprovadas. Verifique o bloqueio com um teste deliberadamente falho em um ramo temporário.

## 5. Evidências visuais

Após uma asserção de tela pronta, capture uma imagem. Este exemplo usa o contexto do APK de teste depurável em execução.

```kotlin
val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
val image = requireNotNull(inst.uiAutomation.takeScreenshot())
try {
    inst.targetContext.openFileOutput("home.png", 0).use {
        check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
    }
} finally {
    image.recycle()
}
```

Extraia a imagem **antes de desinstalar o APK ou encerrar o emulador**. Se o Gradle remover o app ao final, use o mecanismo de arquivos adicionais do Android Test Runner ou execute a instrumentação diretamente com ADB. Substitua os pacotes, a atividade e os caminhos. Execute o script abaixo no passo `script` do emulador se optar por ADB. Nesse caso troque a checagem de XML do exemplo anterior pela validação da saída da instrumentação.

```bash
set -euo pipefail
mkdir -p evidence
pkg=com.exemplo.app.debug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am start -W -S -n "$pkg/com.exemplo.app.MainActivity" | tee evidence/start.txt
adb shell am force-stop "$pkg"
adb shell am instrument -w "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee evidence/tests.txt
grep -Eq 'OK \([1-9][0-9]* tests?\)' evidence/tests.txt
adb exec-out run-as "$pkg" cat files/home.png > evidence/home.png
test -s evidence/home.png
```

Capturar uma tela permite revisão humana. Para detectar regressões automaticamente, mantenha imagens aprovadas por dispositivo, densidade, tema, tamanho de fonte e idioma. Congele horários e conteúdo, recorte barras do sistema e compare a imagem com a referência. Anexe a imagem atual, a referência e a diferença. Exija revisão antes de aceitar uma nova referência.

## 6. Desempenho e estresse

1. Gere 1 mil, 10 mil e 100 mil registros sintéticos com distribuição conhecida. Inclua chaves repetidas e datas nos limites do filtro.
2. Separe o custo de geração da medição. Cronometre com `System.nanoTime()` na JVM ou `SystemClock.elapsedRealtime()` no Android.
3. Confira totais, ordenação, idempotência e integridade. Um resultado incorreto deve reprovar mesmo quando rápido.
4. Registre `TotalTime` de `am start -W`, tempo até o conteúdo útil e memória PSS em KiB com `Debug.getPss()`. A primeira tela desenhada pode ainda estar carregando.
5. Compare medições repetidas no mesmo perfil, variante e API. Uma única execução em CI serve para investigação. Para orçamentos de desempenho, use Macrobenchmark em uma variante semelhante à de produção e hardware estável.
6. Após estabelecer uma linha de base, escolha o limite de regressão. Por exemplo, investigue uma piora de 20% na mediana confirmada em duas rodadas. Documente os limites do seu projeto.

## 7. Diagnóstico dentro do aplicativo

Exiba versão, sistema, permissões relevantes, estado das filas, último sucesso e última falha por serviço, com horário e próxima ação. Separe falhas históricas de problemas ativos. Registre códigos curtos no lugar de payloads ou exceções completas. Mantenha os dados no dispositivo. Para exportação opcional, apresente uma prévia e solicite uma ação explícita.

## 8. Rotina de validação

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb devices
./gradlew :app:connectedDebugAndroidTest
```

No Windows, use `gradlew.bat`. Abra a execução no GitHub Actions e baixe o artefato de qualidade. Em caso de falha, identifique o primeiro passo que falhou, confira o relatório e reproduza no mesmo ambiente. Diferencie indisponibilidade de dependências, inicialização do emulador, falha de asserção e erro no aplicativo. Não silencie falhas com repetições ilimitadas.

### Checklist de publicação

- [ ] Testes críticos executados, sem falhas e sem suíte vazia.
- [ ] Migração validada com dados antigos e restauração conferida.
- [ ] Capturas de tela revisadas, incluindo fonte grande e tela pequena quando aplicável.
- [ ] Métricas comparadas com a linha de base compatível.
- [ ] Relatórios sem informações pessoais ou segredos.
- [ ] Pacote, código da versão e certificado conferidos.
- [ ] Atualização e permissões verificadas em aparelho físico para mudanças de risco.
- [ ] Limitações e resultados registrados nas notas da versão.

## 9. Pedido reutilizável para um assistente de programação

> Examine este projeto e adapte o guia à plataforma, aos comandos de build e à CI existentes. Identifique os fluxos críticos. Implemente testes de unidade, integração, navegação, estresse, desempenho e capturas com dados sintéticos. Inclua diagnóstico local sem coleta externa. Separe validação e assinatura. Execute os testes disponíveis, investigue as falhas e entregue os relatórios, comandos de reprodução e limitações. Preserve o histórico e os dados do usuário. Não publique uma nova versão sem autorização.

## Referências

- [Testes no Android](https://developer.android.com/training/testing)
- [Testes de interface Compose](https://developer.android.com/develop/ui/compose/testing)
- [Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview)
- [Workflows reutilizáveis](https://docs.github.com/actions/sharing-automations/reusing-workflows)
- [Android Emulator Runner](https://github.com/ReactiveCircus/android-emulator-runner)
