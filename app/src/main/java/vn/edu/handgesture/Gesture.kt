package vn.edu.handgesture

enum class Gesture(val modelLabel: String, val vietnamese: String) {
    OPEN_PALM("Open_Palm", "Xòe bàn tay"),
    CLOSED_FIST("Closed_Fist", "Nắm tay"),
    THUMB_UP("Thumb_Up", "Giơ ngón cái"),
    VICTORY("Victory", "Tạo chữ V");

    companion object {
        const val MIN_SCORE = 0.65f

        fun fromPrediction(label: String, score: Float): Gesture? =
            entries.firstOrNull { it.modelLabel == label && score >= MIN_SCORE }
    }
}
