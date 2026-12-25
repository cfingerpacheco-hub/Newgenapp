# PlaylistDrop — Android (alpha 1.0)

Aplicativo nativo Android para converter **arquivos locais de áudio e vídeo** em MP3 ou WAV, em lote. Não usa um servidor, conta, internet durante a conversão ou API paga. Não recebe links de playlists do YouTube nem extrai músicas de plataformas. Importe arquivos de mídia próprios ou autorizados acessíveis pelo seletor de arquivos Android.

**Status:** código-fonte inicial, sem APK compilado. O ambiente de criação não possui Android SDK, Gradle nem NDK; a compilação e os testes do dispositivo ainda são necessários. Não considere uma versão pronta para distribuição até passar pelo checklist abaixo.

## Recursos implementados em código

- Android 10+ (minSdk 29), alvo API 35.
- Seleção de até 100 arquivos por lote, com seleção individual e supressão de URI duplicada na fila.
- Recepção de arquivos de áudio/vídeo pelo menu Compartilhar.
- MP3: opções 128, 192 e 320 kbps (bitrates efetivos dependem da amostragem e do codificador).
- WAV PCM de 16 bits; mono e estéreo.
- Conversão local: MediaExtractor, MediaCodec e LAME via JNI.
- Serviço em primeiro plano com notificação, progresso da faixa, pausa/retomada e cancelamento cooperativo.
- Salvamento pelo MediaStore em Music/PlaylistDrop.
- Resumo da última sessão, contagem de falhas e detalhes de erros.

**Limitações atuais:** não baixa mídia de links, não organiza automaticamente metadados de artista, não tem player, não retoma a fila caso o processo seja encerrado, não possui histórico individual persistente nem exportação ZIP. O suporte aos formatos de entrada depende dos decodificadores Android instalados. Vídeos com múltiplas faixas de áudio usam a primeira. Áudio multicanal não é suportado. Arquivos já convertidos permanecem no armazenamento; duplicatas de saída podem receber nomes distintos pelo MediaStore. A pausa ocorre nos pontos seguros do processamento; a interrupção do sistema pode abortar a sessão. Na qualidade MP3, recodificar a 320 kbps não melhora a fonte original.

## Opção 1 — GitHub Actions (gerar APK sem SDK local)

1. Crie um repositório GitHub privado e copie **o conteúdo da pasta PlaylistDrop** para sua raiz, incluindo a pasta oculta `.github`.
2. Na aba Actions, execute **Build Android APK** (Run workflow). O workflow também é acionado por push na branch main.
3. Se a compilação for bem-sucedida, abra a execução e baixe o artefato `PlaylistDrop-debug`.
4. Extraia `app-debug.apk` do artefato e teste no dispositivo. Para instalação manual, permita temporariamente a instalação de apps desconhecidos apenas para o aplicativo que abre o APK; desative novamente após instalar.
5. Para distribuições duradouras, gere uma chave própria de assinatura (não compartilhe a chave), configure uma build release e faça testes adicionais. A build debug usa assinatura de desenvolvimento, não deve ser tratada como release final.

A compilação precisa de acesso aos repositórios Maven/Google, SDK Android e código-fonte do LAME. Caso o download do código LAME falhe, obtenha a versão 3.100 na página oficial do LAME e extraia para `app/src/main/cpp/lame`. Não é necessário baixar nenhuma música para construir/testar o app.

## Opção 2 — Android Studio

1. Instale Android Studio com JDK 17, Android SDK Platform 35, Build Tools 35.0.0, NDK 28.0.13004108, CMake 3.22.1 e Gradle compatível 8.9.
2. Em Linux/macOS/Git Bash ou WSL, execute `bash scripts/prepare_lame.sh` na raiz. Alternativa no Windows: baixe o código-fonte LAME 3.100 da distribuição oficial e extraia para `app/src/main/cpp/lame`. A pasta deve conter `include/lame.h` diretamente.
3. Abra a raiz do projeto no Android Studio e aguarde o Gradle Sync. Use Gradle 8.9 (AGP 8.7.3).
4. Execute Build > Assemble Project ou `gradle :app:assembleDebug`.
5. O APK será criado em `app/build/outputs/apk/debug/app-debug.apk` se não houver erros.

## Checklist de teste no Samsung S23

Use arquivos próprios de teste. Comece com um WAV estéreo curto, depois um MP4 local com áudio e um M4A. Confira:

- Instalação, abertura, tema escuro e layout sem sobreposição de barras.
- Seleção múltipla, seleção individual e compartilhamento de arquivo pelo app Meus Arquivos.
- MP3 em 128/192/320 kbps e WAV: o arquivo abre no player local, duração e canais correspondem à entrada.
- Conversão com a tela apagada e app em segundo plano.
- Pausa, retomada, cancelamento e notificação.
- Erro em arquivo incompatível sem travar o restante da fila.
- Remoção de saída parcial em caso de cancelamento.
- Ausência de acesso de internet: ative modo avião e converta os arquivos locais.
- Atualização da sessão e localização do arquivo em Music/PlaylistDrop.

## Dependências e licença

O código nativo usa LAME 3.100 (LGPL), baixado separadamente durante a compilação por `scripts/prepare_lame.sh` e ligado como biblioteca compartilhada. A distribuição oficial inclui a licença e os fontes do LAME. Ao redistribuir binários, inclua os avisos de licenças aplicáveis, acesso ao código-fonte correspondente do LAME, incluindo eventuais alterações, e cumpra as obrigações de substituição/modificação previstas pela LGPL. Este projeto não inclui binários de terceiros nem material musical.

Referência do projeto LAME: https://lame.sourceforge.io/
