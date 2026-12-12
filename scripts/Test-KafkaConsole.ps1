param([string]$KafkaHome)
$ErrorActionPreference = 'Stop'
$project = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$topic = "facture.console-$([Guid]::NewGuid().ToString('N'))"
$message = 'web:FACTURES'
$broker = 'kafka-broker:29092'

function Start-KafkaProcess([string]$Name, [string[]]$Arguments, [int]$Port) {
    $process = Start-Process -FilePath $java -ArgumentList $Arguments -WindowStyle Hidden -PassThru `
        -WorkingDirectory $run -RedirectStandardOutput "$run/$Name.out.log" -RedirectStandardError "$run/$Name.err.log"
    $started.Add($process)
    for ($i = 0; $i -lt 90; $i++) {
        if ($process.HasExited) { throw "$Name failed. See $run/$Name.err.log" }
        $socket = [Net.Sockets.TcpClient]::new()
        try {
            if ($socket.ConnectAsync('127.0.0.1', $Port).Wait(500) -and $socket.Connected) { return }
        } catch [AggregateException] { } finally { $socket.Dispose() }
        Start-Sleep -Milliseconds 500
    }
    throw "$Name did not start on port $Port."
}

Push-Location $project
$started = [Collections.Generic.List[Diagnostics.Process]]::new()
try {
    if ($KafkaHome) {
        # Run the native exercise in isolation, including when Docker is using 9092.
        $kafka = (Resolve-Path -LiteralPath $KafkaHome).Path
        $java = (Get-Command java -ErrorAction Stop).Source
        $run = (New-Item -ItemType Directory -Path ".runtime/$topic").FullName
        $broker = '127.0.0.1:19092'
        foreach ($port in @(12181,19092)) {
            $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $port)
            try { $listener.Start() } finally { $listener.Stop() }
        }
        @('dataDir=./zookeeper','clientPort=12181','clientPortAddress=127.0.0.1','admin.enableServer=false') |
            Set-Content -LiteralPath "$run/zk.properties" -Encoding ascii
        $cp = @('-Xmx256m','-cp', ('"' + $kafka + '/libs/*"'))
        Start-KafkaProcess 'zookeeper' ($cp + @('org.apache.zookeeper.server.quorum.QuorumPeerMain','zk.properties')) 12181
        Start-KafkaProcess 'broker' ($cp + @('kafka.Kafka',('"' + $kafka + '/config/server.properties"'),
            '--override','zookeeper.connect=127.0.0.1:12181','--override','log.dirs=./kafka-data',
            '--override',"listeners=PLAINTEXT://$broker",'--override',"advertised.listeners=PLAINTEXT://$broker")) 19092
        $tools = @('-cp', "$kafka/libs/*")
        & $java @tools org.apache.kafka.tools.TopicCommand --bootstrap-server $broker --create --topic $topic --partitions 1 --replication-factor 1
        if ($LASTEXITCODE) { throw 'Topic creation failed.' }
        $message | & $java @tools kafka.tools.ConsoleProducer --bootstrap-server $broker --topic $topic
        if ($LASTEXITCODE) { throw 'Native producer failed.' }
        $received = & $java @tools org.apache.kafka.tools.consumer.ConsoleConsumer --bootstrap-server $broker --topic $topic --from-beginning --max-messages 1 --timeout-ms 20000
    } else {
        $exec = @('compose','exec','-T','kafka-broker')
        & docker @exec kafka-topics --bootstrap-server $broker --create --topic $topic --partitions 1 --replication-factor 1
        if ($LASTEXITCODE) { throw 'Topic creation failed. Start Docker Compose first.' }
        try {
            $message | & docker @exec kafka-console-producer --bootstrap-server $broker --topic $topic
            if ($LASTEXITCODE) { throw 'Docker producer failed.' }
            $received = & docker @exec kafka-console-consumer --bootstrap-server $broker --topic $topic --from-beginning --max-messages 1 --timeout-ms 20000
            if ($LASTEXITCODE) { throw 'Docker consumer failed.' }
        } finally {
            & docker @exec kafka-topics --bootstrap-server $broker --delete --topic $topic
        }
    }
    if ($received -cne $message) { throw "Expected $message, received $received" }
    Write-Host "Verified $broker - $received"
} finally {
    $started.Reverse()
    foreach ($process in $started) {
        if (-not $process.HasExited) { $process.Kill(); $process.WaitForExit() }
        $process.Dispose()
    }
    Pop-Location
}
