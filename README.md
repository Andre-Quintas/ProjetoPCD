# ProjetoPCD_26_27_IscoT

## Arquitetura atual

O codigo esta organizado em `iscot.events`, `iscot.enums`, `iscot.client` e `iscot.server`. O servidor aceita ligacoes TCP, cria uma thread por cliente, valida e confirma o registo (`SENSOR`, `DECIDER` ou `ACTUATOR`) e encaminha eventos entre clientes da mesma area.

O servidor tem uma fila FIFO para cada topico (`SENSOR` e `HIGHLEVEL`). Para cada evento, envia-o aos consumidores ligados na area correspondente e espera por confirmacoes de consumo, ate ao limite configurado. Os eventos publicados usam IDs unicos; cada confirmacao identifica o evento e o consumidor. `ConsumptionAck` e o tipo de mensagem usado para esse protocolo.

Os sensores publicam medições, os decisores recebem eventos SENSOR e publicam ordens HIGHLEVEL, e os atuadores recebem ordens. A coordenacao das confirmacoes usa `ModifiedCountDownLatch`, implementado no projeto.

## Executar o servidor

No PowerShell, compile o projeto e execute o servidor:

```text
$sources = Get-ChildItem -Path src -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
javac -encoding UTF-8 -d bin $sources
java -cp bin iscot.server.IscoTServer [port]
```

Sem argumento, o servidor usa a porta `5000`. O protocolo comeca com um `RegistrationEvent`; o cliente recebe outro `RegistrationEvent` com o ID atribuido. Depois do registo, sensores e decisores podem publicar objetos `Event`. Decisores e atuadores confirmam os eventos recebidos com `ConsumptionAck`, usando o mesmo `ObjectOutputStream` da ligacao.

Para evitar bloqueios na negociacao dos cabecalhos, cliente e servidor criam e fazem `flush` do `ObjectOutputStream` antes de criar o `ObjectInputStream`.
