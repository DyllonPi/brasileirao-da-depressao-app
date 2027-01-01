# Assinatura permanente do APK Android

## Objetivo

A partir da configuração desta chave, todas as versões Release devem usar a mesma keystore. Não substitua nem recrie a keystore depois da primeira publicação.

O APK 1.1.1 foi assinado com uma chave de depuração efêmera do GitHub Actions. A chave privada original não está disponível; portanto, um APK assinado com a nova chave não pode atualizar diretamente uma instalação 1.1.1 existente. Mantenha a Release 1.1.1 como latest até existir um plano de migração validado.

## 1. Gerar uma keystore no computador Windows

No PowerShell, execute na pasta segura onde deseja guardar a chave:

```powershell
keytool -genkeypair -v -keystore brasileirao-release.jks -alias brasileiraodadepressao-release -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Brasileirao da Depressao, OU=Android, O=Brasileirao da Depressao, C=BR"
```

O keytool solicitará a senha da keystore. Use uma senha forte e exclusiva. Quando perguntar a senha da chave do alias, pressione Enter para usar a mesma senha. Guarde a senha em um gerenciador de senhas e mantenha duas cópias de segurança da keystore em locais privados.

## 2. Criar o valor Base64 para o GitHub

Na mesma pasta:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes(".\brasileirao-release.jks")) | Set-Clipboard
```

Isso copia o conteúdo Base64 para a área de transferência. Não publique esse conteúdo, não o envie em mensagens e não o coloque no repositório.

## 3. Cadastrar os quatro GitHub Actions Secrets

Abra Settings → Secrets and variables → Actions → New repository secret no repositório.

Cadastre:

- `ANDROID_KEYSTORE_BASE64`: conteúdo Base64 copiado no passo 2.
- `ANDROID_KEYSTORE_PASSWORD`: senha da keystore.
- `ANDROID_KEY_ALIAS`: `brasileiraodadepressao-release`.
- `ANDROID_KEY_PASSWORD`: senha da chave (a mesma senha se foi pressionado Enter).

Nunca coloque esses valores no código, em Issues, em logs ou nesta conversa.

## 4. Validar

Execute manualmente o workflow **Build and publish Android APK** com `publish_release=false`. O workflow deve compilar o APK Release, validar a assinatura e armazenar o APK como artifact por 14 dias. Não marque a nova versão como latest até resolver a migração da instalação 1.1.1.

## 5. Regra permanente

Não perca nem substitua a keystore. Toda atualização futura precisa usar exatamente essa mesma chave. Se a chave for perdida, não será possível atualizar instalações assinadas com ela por meio da instalação normal do Android.
