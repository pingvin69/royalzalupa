package com.royalesight.app.data

import kotlinx.serialization.Serializable

data class ClashCard(
    val id: String,
    val nameEn: String,
    val nameRu: String,
    val shortRu: String,
    val elixir: Int
)

data class TrackedCard(
    val card: ClashCard,
    val confirmed: Boolean,
    val isEvolution: Boolean = false,
    val probability: Int = 100
)

@Serializable
data class SeenCardDto(
    val nameEn: String = "",
    val nameRu: String = "",
    val isEvolution: Boolean = false,
    val confidence: Double = 0.0
)

@Serializable
data class PredictedCardDto(
    val nameEn: String = "",
    val nameRu: String = "",
    val probability: Int = 60
)

@Serializable
data class FrameAnalysisDto(
    val screenState: String = "other",
    val opponentName: String = "",
    val timeRemaining: String = "",
    val isDoubleElixir: Boolean = false,
    val opponentCardsSeen: List<SeenCardDto> = emptyList(),
    val predictedArchetype: String = "",
    val predictedRemainingCards: List<PredictedCardDto> = emptyList(),
    val tacticalTip: String = "",
    val summary: String = ""
)

object CardCatalog {
    val cards: List<ClashCard> = listOf(
        ClashCard("hog-rider", "Hog Rider", "Всадник на кабане", "Хог", 4),
        ClashCard("royal-giant", "Royal Giant", "Королевский гигант", "Кор. гиг", 6),
        ClashCard("golem", "Golem", "Голем", "Голем", 8),
        ClashCard("lava-hound", "Lava Hound", "Адская гончая", "Лава", 7),
        ClashCard("balloon", "Balloon", "Шар", "Шар", 5),
        ClashCard("goblin-barrel", "Goblin Barrel", "Гоблинская бочка", "Бочка", 3),
        ClashCard("miner", "Miner", "Шахтёр", "Шахтёр", 3),
        ClashCard("graveyard", "Graveyard", "Кладбище", "Кладбище", 5),
        ClashCard("x-bow", "X-Bow", "Арбалет", "Арбалет", 6),
        ClashCard("mortar", "Mortar", "Мортира", "Мортира", 4),
        ClashCard("battle-ram", "Battle Ram", "Боевой таран", "Таран", 4),
        ClashCard("royal-hogs", "Royal Hogs", "Королевские кабаны", "Кабаны", 5),
        ClashCard("pekka", "P.E.K.K.A", "П.Е.К.К.А.", "П.Е.К.К.А.", 7),
        ClashCard("mega-knight", "Mega Knight", "Мегарыцарь", "Мегарыцарь", 7),
        ClashCard("royal-recruits", "Royal Recruits", "Королевские рекруты", "Рекруты", 7),
        ClashCard("knight", "Knight", "Рыцарь", "Рыцарь", 3),
        ClashCard("valkyrie", "Valkyrie", "Валькирия", "Валька", 4),
        ClashCard("ice-golem", "Ice Golem", "Ледяной голем", "Лед. голем", 2),
        ClashCard("bandit", "Bandit", "Бандитка", "Бандитка", 3),
        ClashCard("royal-ghost", "Royal Ghost", "Королевский призрак", "Призрак", 3),
        ClashCard("fisherman", "Fisherman", "Рыбак", "Рыбак", 3),
        ClashCard("lumberjack", "Lumberjack", "Дровосек", "Дровосек", 4),
        ClashCard("night-witch", "Night Witch", "Ночная ведьма", "Ноч. ведьма", 4),
        ClashCard("musketeer", "Musketeer", "Мушкетёр", "Мушкетёр", 4),
        ClashCard("archers", "Archers", "Лучницы", "Лучницы", 3),
        ClashCard("firecracker", "Firecracker", "Огненная лучница", "Файркрекер", 3),
        ClashCard("princess", "Princess", "Принцесса", "Принцесса", 3),
        ClashCard("electro-wizard", "Electro Wizard", "Громовержец", "Громов.", 4),
        ClashCard("ice-wizard", "Ice Wizard", "Ледяной колдун", "Лед. колдун", 3),
        ClashCard("magic-archer", "Magic Archer", "Магический лучник", "Маг. лучн.", 4),
        ClashCard("baby-dragon", "Baby Dragon", "Дракончик", "Дракончик", 4),
        ClashCard("inferno-dragon", "Inferno Dragon", "Пламенный дракон", "Плам. драк.", 4),
        ClashCard("skeletons", "Skeletons", "Скелеты", "Скелеты", 1),
        ClashCard("ice-spirit", "Ice Spirit", "Ледяной дух", "Лед. дух", 1),
        ClashCard("electro-spirit", "Electro Spirit", "Электродух", "Эл. дух", 1),
        ClashCard("goblin-gang", "Goblin Gang", "Банда гоблинов", "Банда", 3),
        ClashCard("bats", "Bats", "Летучие мыши", "Мыши", 2),
        ClashCard("little-prince", "Little Prince", "Маленький принц", "Мал. принц", 3),
        ClashCard("mighty-miner", "Mighty Miner", "Шустрый шахтёр", "Шуст. шахт.", 4),
        ClashCard("cannon", "Cannon", "Пушка", "Пушка", 3),
        ClashCard("tesla", "Tesla", "Тесла", "Тесла", 4),
        ClashCard("inferno-tower", "Inferno Tower", "Адская башня", "Ад. башня", 5),
        ClashCard("bomb-tower", "Bomb Tower", "Башня-бомбёжка", "Бомбёжка", 4),
        ClashCard("tombstone", "Tombstone", "Надгробие", "Надгробие", 3),
        ClashCard("the-log", "The Log", "Бревно", "Бревно", 2),
        ClashCard("zap", "Zap", "Разряд", "Разряд", 2),
        ClashCard("barbarian-barrel", "Barbarian Barrel", "Бочка с варваром", "Варв. бочка", 2),
        ClashCard("arrows", "Arrows", "Стрелы", "Стрелы", 3),
        ClashCard("tornado", "Tornado", "Торнадо", "Торнадо", 3),
        ClashCard("earthquake", "Earthquake", "Землетрясение", "Землетряс", 3),
        ClashCard("fireball", "Fireball", "Огненный шар", "Фаербол", 4),
        ClashCard("poison", "Poison", "Яд", "Яд", 4),
        ClashCard("lightning", "Lightning", "Молния", "Молния", 6),
        ClashCard("rocket", "Rocket", "Ракета", "Ракета", 6)
    )

    private fun normalize(text: String): String =
        text.lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^a-zа-я0-9]+"), " ")
            .trim()

    fun resolve(nameEn: String, nameRu: String): ClashCard {
        val enNorm = normalize(nameEn)
        val ruNorm = normalize(nameRu)
        cards.firstOrNull { card ->
            normalize(card.nameEn) == enNorm ||
                normalize(card.nameRu) == ruNorm ||
                normalize(card.shortRu) == ruNorm
        }?.let { return it }

        val label = nameRu.ifBlank { nameEn }.ifBlank { "Карта" }
        return ClashCard(
            id = normalize(nameEn.ifBlank { label }).replace(" ", "-"),
            nameEn = nameEn.ifBlank { label },
            nameRu = label,
            shortRu = if (label.length > 10) label.take(9) + "." else label,
            elixir = 3
        )
    }

    fun averageElixir(slots: List<TrackedCard>): Double {
        if (slots.isEmpty()) return 0.0
        val avg = slots.sumOf { it.card.elixir }.toDouble() / slots.size
        return kotlin.math.round(avg * 10.0) / 10.0
    }
}
