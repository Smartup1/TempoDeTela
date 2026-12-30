# Tempo de Tela

Bloqueia o celular quando acaba o tempo da sessão. Os responsáveis podem habilitar desafios educativos para liberar um bônus de tempo.

## Como funciona
1. Você cria uma senha (4 a 8 números) e escolhe o tempo (15 min, 30 min, 1 h... ou outro valor).
2. Toca em **Iniciar sessão** e entrega o celular.
3. Faltando 5 min e 1 min aparece um aviso. Ao zerar, a tela de bloqueio cobre tudo.
4. A criança não consegue sair pelo Voltar/Início/recentes: a tela de bloqueio volta em menos de 1 segundo.
5. A senha dos pais libera o celular; se os desafios estiverem habilitados, a criança também pode ganhar minutos extras após uma sessão expirar. 5 erros seguidos travam o teclado (30 s, 1 min, 2 min... até 5 min).
6. Ligações recebidas podem ser atendidas. O botão "Chamada de emergência" abre o discador por 45 s.
7. Se o celular reiniciar, o bloqueio volta sozinho.

## Desafios educativos (offline)

- Na tela inicial, abra **Configurar desafios** e confirme a senha dos pais.
- Ative os desafios, selecione a faixa de idade, as matérias, os minutos por desafio e o limite diário de bônus.
- Quando a sessão terminar naturalmente, a tela de bloqueio oferece um desafio. Três respostas corretas liberam uma sessão extra. Erros mostram a resposta correta, sem perda de pontos.
- O bônus padrão é de 5 minutos por desafio, até 15 minutos por dia. A configuração começa desativada. O último bônus pode ser parcial para respeitar a cota diária.
- O bloqueio manual não permite ganhar bônus. O limite diário persiste entre sessões e reinicializações. Não é um controle à prova de alterações do relógio do aparelho.
- A senha dos pais e as chamadas de emergência continuam disponíveis; feche a janela do desafio para acessar esses controles.
- O tempo extra, assim como a sessão original, é tempo corrido. Rotinas, tarefas domésticas e relatórios ficam para versões futuras.

## Gerar o APK (sem instalar nada no computador)
1. Crie uma conta grátis em github.com e um repositório novo.
2. Envie **todos os arquivos desta pasta** (inclusive a pasta `.github`) para o repositório.
3. Abra a aba **Actions**, escolha **Gerar APK** e espere uns 5 minutos.
4. Entre na execução concluída e baixe **TempoDeTela-APK** (é um .zip com o `app-debug.apk`).
5. No celular: abra o APK e permita "instalar apps desconhecidos" quando pedir.

## Gerar o APK pelo Android Studio
Abra esta pasta no Android Studio e use **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
O arquivo sai em `app/build/outputs/apk/debug/app-debug.apk`.

## Primeiro uso (no celular da criança)
Abra o app, crie a senha e, na tela inicial, conceda as permissões:
- **Exibir sobre outros apps** (obrigatória; sem ela o bloqueio não funciona).
- Notificações (mostra o tempo restante).
- Sem economia de bateria (evita que o sistema feche o app).
- Proteção contra desinstalação (o app vira administrador do dispositivo).

## Limites
É um bloqueio "por software". Uma criança que conheça bem o Android pode, durante a sessão
(antes de bloquear), forçar a parada do app em Configurações. Para um controle mais forte
use também o Google Family Link.
Se esquecer a senha: reinicie em Modo Seguro, desative o administrador em
Configurações > Segurança e desinstale o app.
"# TelaBlockChild" 
