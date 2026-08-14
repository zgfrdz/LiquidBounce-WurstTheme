package net.ccbluex.liquidbounce.features.command.commands.client.client

import net.ccbluex.liquidbounce.features.command.builder.CommandBuilder
import net.ccbluex.liquidbounce.utils.client.chat
import net.ccbluex.liquidbounce.utils.client.regular

object CommandClientIntegrationSubcommand {
    fun integrationCommand() = CommandBuilder.begin("integration")
        .hub()
        .subcommand(resetSubcommand())
        .build()

    private fun resetSubcommand() = CommandBuilder.begin("reset").handler {
        chat(regular("Web theme integration is disabled. Native Minecraft/Wurst-style rendering is active."))
    }.build()
}
