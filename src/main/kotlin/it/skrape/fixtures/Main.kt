package it.skrape.fixtures

private const val USAGE = "browser-fixtures [--port 0..65535] [--bind 127.0.0.1|0.0.0.0]"

internal fun main(args: Array<String>) {
    if (args.singleOrNull() == "--help") return println(USAGE)
    var port = 8080
    var bind = "127.0.0.1"
    val options = args.iterator()
    while (options.hasNext()) {
        val key = options.next()
        require(options.hasNext()) { USAGE }
        val value = options.next()
        when (key) {
            "--port" -> port = requireNotNull(value.toIntOrNull()?.takeIf { it in 0..65535 }) { USAGE }
            "--bind" -> bind = value
            else -> throw IllegalArgumentException(USAGE)
        }
    }
    val fixtures = Fixtures(port, bind)
    Runtime.getRuntime().addShutdownHook(Thread(fixtures::close))
    println(fixtures.baseUrl)
}
