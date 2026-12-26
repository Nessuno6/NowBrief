package com.kakao.taxi.data.model

enum class NewsInterestGroup(val label: String) {
    ESSENTIALS("Top & world"),
    TECH_SCIENCE("Tech & science"),
    LIFE_CULTURE("Business, lifestyle & culture"),
}

/**
 * Built-in keyless news interest topics. Each topic maps to curated RSS feeds and/or
 * localized Google News RSS search queries — zero API keys, zero quotas.
 */
enum class NewsInterestTopic(
    val key: String,
    val label: String,
    val categoryName: String,
    val group: NewsInterestGroup,
    val defaultEnabled: Boolean = true,
    val searchQuery: String? = null,
) {
    LOCAL_TOP("local_top", "Top local", "General", NewsInterestGroup.ESSENTIALS, defaultEnabled = true),
    WORLD("world", "World", "World", NewsInterestGroup.ESSENTIALS, defaultEnabled = true),
    TECHNOLOGY("technology", "Technology", "Technology", NewsInterestGroup.TECH_SCIENCE, defaultEnabled = true),
    AI_ROBOTICS("ai_robotics", "AI & Robotics", "AI", NewsInterestGroup.TECH_SCIENCE, defaultEnabled = false, searchQuery = "artificial intelligence OR robotics"),
    ANDROID_MOBILE("android_mobile", "Android & Galaxy", "Mobile", NewsInterestGroup.TECH_SCIENCE, defaultEnabled = false, searchQuery = "Android OR Samsung Galaxy OR smartphones"),
    SCIENCE("science", "Science", "Science", NewsInterestGroup.TECH_SCIENCE, defaultEnabled = true),
    SPACE("space", "Space", "Space", NewsInterestGroup.TECH_SCIENCE, defaultEnabled = false, searchQuery = "space exploration OR NASA OR ESA OR astronomy"),
    GAMING("gaming", "Gaming", "Gaming", NewsInterestGroup.TECH_SCIENCE, defaultEnabled = false, searchQuery = "video games OR PlayStation OR Nintendo OR PC gaming"),
    BUSINESS("business", "Business & Finance", "Business", NewsInterestGroup.LIFE_CULTURE, defaultEnabled = true),
    HEALTH("health", "Health & Wellness", "Health", NewsInterestGroup.LIFE_CULTURE, defaultEnabled = true),
    SPORTS("sports", "Sports", "Sports", NewsInterestGroup.LIFE_CULTURE, defaultEnabled = true),
    ENTERTAINMENT("entertainment", "Entertainment", "Entertainment", NewsInterestGroup.LIFE_CULTURE, defaultEnabled = true),
    CLIMATE_ENERGY("climate_energy", "Climate & Energy", "Climate", NewsInterestGroup.LIFE_CULTURE, defaultEnabled = false, searchQuery = "climate OR renewable energy OR EV"),
    DESIGN("design", "Design & Architecture", "Design", NewsInterestGroup.LIFE_CULTURE, defaultEnabled = false, searchQuery = "industrial design OR architecture OR UI design"),
    ;

    companion object {
        val defaultEnabledKeys: Set<String> = entries.filter { it.defaultEnabled }.map { it.key }.toSet()

        fun fromKey(key: String): NewsInterestTopic? = entries.firstOrNull { it.key == key }
    }
}

data class NewsInterestsConfig(
    val selectedTopics: Set<String> = NewsInterestTopic.defaultEnabledKeys,
    val customTopics: List<String> = emptyList(),
) {
    val totalCount: Int get() = selectedTopics.size + customTopics.size

    val selectedTopicEnums: List<NewsInterestTopic>
        get() = NewsInterestTopic.entries.filter { it.key in selectedTopics }

    fun summaryLabel(): String {
        val parts = mutableListOf<String>()
        if (selectedTopics.isNotEmpty()) {
            parts += "${selectedTopics.size} ${if (selectedTopics.size == 1) "topic" else "topics"}"
        }
        if (customTopics.isNotEmpty()) {
            parts += "${customTopics.size} custom"
        }
        return if (parts.isEmpty()) "All top headlines" else parts.joinToString(" · ")
    }
}
