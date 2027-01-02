# Migração da identidade Android

Esta branch prepara uma instalação paralela à versão antiga, pois a chave de assinatura usada na distribuição 1.1.1 não está mais disponível.

## Nova identidade

- applicationId: `br.com.brasileiraodadepressao.app`
- Namespace Java mantido: `br.com.palpiteiro.app`
- Deep link de autenticação: `brasileirao2027://login-callback`
- Projeto Supabase mantido: `molcumgrqhmefzdrkrsb`

## Ações externas necessárias antes do build final

1. No Firebase Console, registrar um novo aplicativo Android com o package name exato `br.com.brasileiraodadepressao.app`, dentro do projeto Firebase existente `brasileirao-da-depressao`.
2. Baixar o novo `google-services.json` e substituir `app/google-services.json` nesta branch. Não reutilizar o JSON antigo: ele só contém o package name anterior.
3. No Supabase Dashboard, em Authentication > URL Configuration, adicionar `brasileirao2027://login-callback` à lista de Redirect URLs permitidas. Manter também os endereços atuais do site.
4. Confirmar que o provedor Google continua habilitado no Supabase. O fluxo usa Supabase Auth OAuth; não requer trocar o banco nem as contas.

## Migração de dados

- Palpites, ranking e contas usam o projeto Supabase existente e devem ser acessíveis após login com a mesma conta.
- Preferências visuais guardadas no localStorage são locais e podem precisar ser configuradas novamente.
- Não desinstalar a versão antiga antes de validar a nova. Dados que existam exclusivamente no SQLite privado da versão antiga não são migrados automaticamente.

## Critério de liberação

Só gerar/publicar APK depois de adicionar o JSON Firebase correto e validar build, assinatura, login Google, notificações e carregamento dos palpites. Esta alteração não publica release nem altera a versão marcada como latest.
