package pe.ruletea.engine

import java.text.Normalizer
import java.util.Locale

/** One comparison policy for single entry, batch entry, editing and winner selectors.
 * Similar names are not identity: retired people and homonyms retain their original tickets.
 */
object ParticipantNames {
    private val spaces=Regex("[\\s\\p{Z}]+")
    fun key(value: String): String = Normalizer.normalize(value,Normalizer.Form.NFC)
        .trim().lowercase(Locale.ROOT).replace(spaces," ")
}

data class ParticipantEntry(val ticket: Int,val person: FreeParticipant) {
    val number get()=ticket.toString().padStart(2,'0')
    val display get()=number+" · "+person.alias+if(person.retired) " (retirado)" else ""
}

class ParticipantDirectory(people: List<FreeParticipant>) {
    val entries=people.mapIndexed { index,person -> ParticipantEntry(index+1,person) }
    private val byId=entries.associateBy { it.person.id }
    private val byName=entries.groupBy { ParticipantNames.key(it.person.alias) }
    private val names=entries.associate { it.person.id to ParticipantNames.key(it.person.alias) }
    fun entry(id: String?)=byId[id]
    fun duplicates(alias: String,exceptId: String?=null): List<ParticipantEntry> =
        if(alias.isBlank()) emptyList() else byName[ParticipantNames.key(alias)].orEmpty().filter { it.person.id!=exceptId }
    fun find(query: String,includeRetired: Boolean=true,onlyId: String?=null): List<ParticipantEntry> {
        val term=ParticipantNames.key(query)
        val number=term.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.toIntOrNull()
        return entries.filter { entry ->
            (includeRetired || !entry.person.retired) && (onlyId==null || entry.person.id==onlyId) &&
                (if(number!=null) entry.ticket==number else
                    names[entry.person.id].orEmpty().contains(term) || entry.person.id.contains(term,true))
        }
    }
}
