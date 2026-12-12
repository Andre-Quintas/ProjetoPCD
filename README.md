# ProjetoPCD_26_27_IscoT

## Arquitetura atual

O codigo esta organizado em `iscot.events`, `iscot.enums` e `iscot.client`, separando os eventos, os tipos/areas e as interfaces graficas. Essa base e adequada ao dominio do IscoT, mas ainda nao constitui o broker pedido no projeto: os clientes existentes ainda tem TODOs de ligacao, e nao existiam servidor, filas por topico/area nem coordenacao das confirmacoes de consumo.

Os eventos sao agora serializaveis para poderem ser enviados por sockets Java. A primeira versao do servidor fica em `iscot.server.IscoTServer`: aceita ligacoes TCP, cria uma thread por cliente, valida e confirma o registo (`SENSOR`, `DECIDER` ou `ACTUATOR`) e recebe objetos `Event`. O identificador devolvido no `RegistrationEvent` e o ID unico atribuido ao cliente. Registos invalidos sao rejeitados fechando a ligacao.

Esta versao e apenas a infraestrutura de comunicacao e registo. Ainda nao encaminha eventos entre clientes nem implementa filas, subscricoes ou a barreira `ModifiedCountDownLatch` exigida para esperar pelos consumidores.

## Executar o servidor

No PowerShell, compile o projeto e execute o servidor:

```text
$sources = Get-ChildItem -Path src -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
javac -encoding UTF-8 -d bin $sources
java -cp bin iscot.server.IscoTServer [port]
```

Sem argumento, o servidor usa a porta `5000`. O protocolo comeca com um `RegistrationEvent`; o cliente recebe outro `RegistrationEvent` com o ID atribuido. Depois do registo, pode enviar objetos que estendam `Event`. Para evitar bloqueios na negociacao dos cabecalhos, cliente e servidor devem criar e fazer `flush` do `ObjectOutputStream` antes de criar o `ObjectInputStream`.
