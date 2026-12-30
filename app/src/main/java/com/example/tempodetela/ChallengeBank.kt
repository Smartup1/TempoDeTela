package com.example.tempodetela

import kotlin.random.Random

/** Banco de perguntas local. Não coleta dados e não utiliza internet. */
enum class ChallengeSubject(val label: String) {
    MATH("Matemática"), ENGLISH("Inglês"), PORTUGUESE("Português"), LOGIC("Raciocínio lógico")
}

data class ChallengeQuestion(val prompt: String, val answer: String, val choices: List<String>)

data class ChallengeConfig(
    val enabled: Boolean = false,
    val level: Int = 1,
    val reward: Int = 5,
    val dailyLimit: Int = 15,
    val subjects: Set<ChallengeSubject> = ChallengeSubject.values().toSet()
)

object BonusRules {
    fun usedToday(today: Long, recordedDay: Long, recordedUsed: Int): Int =
        if (today > recordedDay) 0 else recordedUsed.coerceAtLeast(0)

    fun available(config: ChallengeConfig, used: Int): Int =
        if (!config.enabled || config.subjects.isEmpty()) 0
        else minOf(config.reward.coerceIn(1, 30),
            (config.dailyLimit.coerceIn(0, 60) - used.coerceAtLeast(0)).coerceAtLeast(0))
}

object ChallengeBank {
    const val REQUIRED_CORRECT = 3
    val levels = listOf("6 a 8 anos", "9 a 11 anos", "12 a 14 anos")

    private fun q(prompt: String, answer: String, vararg alternatives: String): ChallengeQuestion {
        val options = (listOf(answer) + alternatives.toList()).distinct().shuffled()
        return ChallengeQuestion(prompt, answer, options)
    }

    private fun n(prompt: String, answer: Int): ChallengeQuestion {
        val wrong = (-5..5).filter { it != 0 && answer + it >= 0 }.shuffled().take(3)
        val options = (listOf(answer) + wrong.map { answer + it }).map { it.toString() }.shuffled()
        return ChallengeQuestion(prompt, answer.toString(), options)
    }

    private fun math(level: Int): ChallengeQuestion {
        return when (level) {
            0 -> {
                val a = Random.nextInt(1, 11)
                val b = Random.nextInt(1, 11)
                if (Random.nextBoolean()) n("$a + $b = ?", a + b)
                else n("${maxOf(a, b)} − ${minOf(a, b)} = ?", kotlin.math.abs(a - b))
            }
            1 -> {
                val a = Random.nextInt(2, 13)
                val b = Random.nextInt(2, 13)
                if (Random.nextBoolean()) n("$a × $b = ?", a * b)
                else n("${a * b} ÷ $b = ?", a)
            }
            else -> {
                val a = Random.nextInt(2, 16)
                val b = Random.nextInt(2, 11)
                if (Random.nextBoolean()) n("Resolva: $a × $b + $b", a * b + b)
                else n("Quanto é 25% de ${a * 4}?", a)
            }
        }
    }

    private fun logic(level: Int): ChallengeQuestion {
        val a = Random.nextInt(1, 15)
        val step = Random.nextInt(2, if (level == 0) 5 else 12)
        return when (level) {
            0 -> n("Complete: $a, ${a + step}, ${a + step * 2}, ?", a + step * 3)
            1 -> n("Complete: $a, ${a * 2}, ${a * 4}, ?", a * 8)
            else -> n("Complete: $a, ${a + step}, ${a + step * 3}, ${a + step * 6}, ?", a + step * 10)
        }
    }

    private fun english(level: Int): List<ChallengeQuestion> = when(level) {
        0 -> listOf(
            q("Como se diz gato em inglês?", "Cat", "Dog", "Fish", "Bird"),
            q("Como se diz azul em inglês?", "Blue", "Red", "Green", "Yellow"),
            q("O que significa apple?", "Maçã", "Banana", "Pera", "Uva"),
            q("Como se diz água em inglês?", "Water", "Milk", "Juice", "Bread"),
            q("O que significa sun?", "Sol", "Lua", "Chuva", "Nuvem"),
            q("O que significa school?", "Escola", "Casa", "Parque", "Loja")
        )
        1 -> listOf(
            q("Complete: I ___ a student.", "am", "is", "are", "be"),
            q("Qual é o plural de child?", "children", "childs", "childes", "childrens"),
            q("O que significa window?", "Janela", "Porta", "Parede", "Mesa"),
            q("Qual é o contrário de hot?", "Cold", "Big", "Fast", "Tall"),
            q("Complete: She ___ two books.", "has", "have", "am", "are"),
            q("O que significa breakfast?", "Café da manhã", "Almoço", "Jantar", "Lanche")
        )
        else -> listOf(
            q("Complete: Yesterday I ___ to school.", "went", "go", "going", "goes"),
            q("Complete: They ___ playing now.", "are", "is", "am", "be"),
            q("Qual é o passado de eat?", "ate", "eated", "eats", "eating"),
            q("O que significa carefully?", "Cuidadosamente", "Rapidamente", "Raramente", "Sempre"),
            q("Complete: This book is ___ than that one.", "better", "good", "best", "well"),
            q("Qual é o contrário de expensive?", "Cheap", "Heavy", "Quiet", "Large")
        )
    }

    private fun portuguese(level: Int): List<ChallengeQuestion> = when(level) {
        0 -> listOf(
            q("Qual palavra rima com gato?", "Pato", "Bola", "Casa", "Livro"),
            q("Qual é o plural de bola?", "Bolas", "Boles", "Bola", "Bolão"),
            q("Qual palavra começa com a letra M?", "Mesa", "Casa", "Dado", "Sol"),
            q("Quantas sílabas tem a palavra boneca?", "3", "1", "2", "4"),
            q("Qual é o contrário de grande?", "Pequeno", "Alto", "Longo", "Redondo"),
            q("Qual é uma fruta?", "Banana", "Cadeira", "Sapato", "Lápis")
        )
        1 -> listOf(
            q("Qual é o verbo em 'Ana corre no parque'?", "Corre", "Ana", "Parque", "No"),
            q("Qual é o sinônimo de feliz?", "Contente", "Triste", "Cansado", "Bravo"),
            q("Qual é o plural de pão?", "Pães", "Pãos", "Pão", "Pãoses"),
            q("Qual palavra é um adjetivo?", "Bonito", "Mesa", "Correr", "Ontem"),
            q("Qual palavra tem acento corretamente?", "Árvore", "Arvóre", "Arvore", "Arvoré"),
            q("Qual sinal termina uma pergunta?", "?", ".", ",", "!")
        )
        else -> listOf(
            q("Qual é o sujeito em 'Os alunos estudaram'?", "Os alunos", "Estudaram", "Os", "Alunos estudaram"),
            q("Qual palavra é um advérbio?", "Rapidamente", "Rapidez", "Rápido", "Correr"),
            q("Qual é o antônimo de generoso?", "Egoísta", "Bondoso", "Gentil", "Amável"),
            q("Qual está escrita corretamente?", "Exceção", "Esseção", "Excessão", "Eceção"),
            q("Qual palavra é uma conjunção?", "Porque", "Casa", "Verde", "Hoje"),
            q("Qual palavra é um pronome pessoal?", "Nós", "Escola", "Cantar", "Bonito")
        )
    }

    fun next(subject: ChallengeSubject, level: Int, seen: Set<String>): ChallengeQuestion {
        val l = level.coerceIn(0, 2)
        return when (subject) {
            ChallengeSubject.ENGLISH, ChallengeSubject.PORTUGUESE -> {
                val bank = if (subject == ChallengeSubject.ENGLISH) english(l) else portuguese(l)
                (bank.filterNot { it.prompt in seen }.ifEmpty { bank }).random()
            }
            else -> {
                var question = if (subject == ChallengeSubject.MATH) math(l) else logic(l)
                repeat(30) {
                    if (question.prompt !in seen) return question
                    question = if (subject == ChallengeSubject.MATH) math(l) else logic(l)
                }
                question
            }
        }
    }
}
