package io.github.playverse.config

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import io.github.playverse.config.api.Config
import io.github.playverse.config.api.ConfigSide
import io.github.playverse.config.api.Option
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands.argument
import net.minecraft.commands.Commands.literal
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.network.chat.Component

private typealias Context = CommandContext<CommandSourceStack>

/** `/configs` opens the window. Its subcommands change server configs without one, such as from the console. */
internal object ConfigCommand {

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        // Forge Config API Port already has a /config.
        val root = dispatcher.register(
            literal("configs").executes(::open)
                .then(literal("get").requires(::isOperator).then(mod().executes(::list).then(key().executes(::show))))
                .then(literal("set").requires(::isOperator).then(mod().then(key().then(value().executes(::set)))))
                .then(literal("reset").requires(::isOperator).then(mod().then(key().executes(::reset))))
                .then(literal("reload").requires(::isOperator).executes(::reload))
        )
        dispatcher.register(literal("설정").executes(::open).redirect(root))
    }

    private fun isOperator(source: CommandSourceStack) = source.hasPermission(2)

    private fun mod() = argument("mod", StringArgumentType.word()).suggests { _, builder ->
        SharedSuggestionProvider.suggest(ConfigRegistry.of(ConfigSide.SERVER).map { it.modId }, builder)
    }

    private fun key() = argument("key", StringArgumentType.word()).suggests { context, builder ->
        SharedSuggestionProvider.suggest(context.config().options.map { it.key }, builder)
    }

    private fun value() = argument("value", StringArgumentType.greedyString()).suggests { context, builder ->
        SharedSuggestionProvider.suggest(context.option().kind.suggestions, builder)
    }

    private fun open(context: Context): Int {
        if (!ConfigSync.send(context.source.playerOrException, ConfigValuesPayload.Reason.COMMAND)) fail("설정 창을 열려면 클라이언트에도 Universal Config가 있어야 합니다.")
        return 1
    }

    private fun list(context: Context): Int {
        val options = context.config().options
        options.forEach { context.reply(describe(it)) }
        return options.size
    }

    private fun show(context: Context): Int {
        context.reply(describe(context.option()))
        return 1
    }

    private fun set(context: Context): Int {
        val option = context.option()
        change(option, StringArgumentType.getString(context, "value"))
        context.reply(describe(option), true)
        return 1
    }

    private fun <T : Any> change(option: Option<T>, text: String) = try {
        option.value = option.kind.parse(text)
    } catch (e: IllegalArgumentException) {
        fail("잘못된 값입니다: ${e.message}")
    }

    private fun reset(context: Context): Int {
        val option = context.option()
        option.reset()
        context.reply(describe(option), true)
        return 1
    }

    private fun reload(context: Context): Int {
        val configs = ConfigRegistry.of(ConfigSide.SERVER)
        configs.forEach(Config::reload)
        context.reply(Component.literal("설정 파일 ${configs.size}개를 다시 읽었습니다."), true)
        return configs.size
    }

    private fun describe(option: Option<*>): Component = Component.literal("${option.key} = ").append(Component.literal(option.toJson().asString).withStyle(ChatFormatting.AQUA))

    private fun Context.config(): Config {
        val id = StringArgumentType.getString(this, "mod")
        return ConfigRegistry.find(id, ConfigSide.SERVER) ?: fail("서버 설정이 없는 모드입니다: $id")
    }

    private fun Context.option(): Option<*> {
        val key = StringArgumentType.getString(this, "key")
        return config().options.find { it.key == key } ?: fail("없는 설정입니다: $key")
    }

    private fun Context.reply(message: Component, isBroadcast: Boolean = false) = source.sendSuccess({ message }, isBroadcast)

    private fun fail(message: String): Nothing = throw SimpleCommandExceptionType(Component.literal(message)).create()
}
