package pe.ruletea.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import pe.ruletea.engine.*
import java.util.UUID

internal enum class OpsTab(val title: String) { MODE("Modalidad"), GIFTS("Obsequios"), PEOPLE("Participantes"), WINNERS("Ganadores"), DELIVERIES("Entregas"), BRAND("Marca y cierre") }

@Composable
internal fun EventOperationsScreen(settings: ShowSettings,ops: EventOperations,history: List<ResultEntry>,
    busy: Boolean,status: String,command: (EventCommand)->Unit,pickPhoto: (String?)->Unit,export: ()->Unit,back: ()->Unit,initialTab: OpsTab=OpsTab.GIFTS,
    guideStep: SetupStep?=null,guideNext: ()->Unit={},editCasillas: (()->Unit)?=null,chooseMode: (()->Unit)?=null,
    operationRevision: Long=0,archive: ((CharArray)->Unit)?=null,archiveStatus: String="") {
    var tab by rememberSaveable(ops.eventId,initialTab) { mutableStateOf(initialTab) }
    var addGift by remember { mutableStateOf(false) }
    var addPerson by remember { mutableStateOf(false) }
    var batchDialog by remember { mutableStateOf(false) }
    val savedMode=ops.modeDraft(settings)
    var modeDraft by remember(ops.eventId,ops.drawRules,settings.wheel,guideStep) { mutableStateOf(savedMode) }
    val modeDirty=guideStep==SetupStep.MODE && modeDraft!=savedMode
    var leaveModeDialog by remember { mutableStateOf(false) }
    fun requestBack() { if(!busy) { if(modeDirty) leaveModeDialog=true else back() } }
    var editGift by remember { mutableStateOf<EventGift?>(null) }
    var editPerson by remember { mutableStateOf<FreeParticipant?>(null) }
    var retireGift by remember { mutableStateOf<EventGift?>(null) }
    var retirePerson by remember { mutableStateOf<FreeParticipant?>(null) }
    var deliveryRound by remember { mutableStateOf<RoundRecord?>(null) }
    var assignRound by remember { mutableStateOf<RoundRecord?>(null) }
    var winnerFilter by remember(ops.eventId) { mutableStateOf("Todos") }
    var giftFilter by remember(ops.eventId) { mutableStateOf(InventoryFilter.ALL) }
    var deliveryFilter by remember(ops.eventId) { mutableStateOf("Pendientes") }
    var archiveDialog by remember(ops.eventId) { mutableStateOf(false) }
    var brandDialog by remember { mutableStateOf(false) }
    var modeDialog by remember { mutableStateOf(false) }
    var closeDialog by remember { mutableStateOf(false) }
    var query by rememberSaveable(tab) { mutableStateOf("") }
    val listState=rememberLazyListState()
    LaunchedEffect(tab) { listState.scrollToItem(0) }
    val editable=!busy && !ops.closed
    val overview=remember(history,ops) { EventOverview(ops,history) }
    val rounds=overview.rounds
    val assigned=overview.assigned
    fun prizeOf(r: RoundRecord)=overview.prize(r)
    val participantLimit=EventOperations.PARTICIPANT_LIMIT
    val eligible=remember(ops) { ops.eligibleParticipants().map { it.value.id }.toSet() }
    val confirmedWinners=remember(ops) { ops.confirmedWinnerIds() }
    val deliveryCounts=remember(ops.deliveries) { ops.deliveries.groupingBy { it.participantId }.eachCount() }
    val directory=overview.directory
    val filteredPeople=remember(directory,query) { directory.find(query) }
    val filteredGifts=remember(overview,query,giftFilter) { overview.findGifts(query,giftFilter) }
    val pendingDeliveries=remember(overview,query) { overview.findOutstanding(query) }
    val deliveredRows=remember(overview,query) { overview.findDeliveries(query) }
    val filter=WinnerState.entries.firstOrNull { it.label==winnerFilter }
    val visibleRounds=remember(overview,query,filter) { overview.findRounds(query,filter) }
    val visibleLegacy=remember(overview,query,filter) { overview.findLegacyDeliveries(query,filter) }
    val unassigned=remember(overview) { rounds.count { overview.state(it)==WinnerState.UNASSIGNED } }
    BackHandler { requestBack() }
    Surface(Modifier.fillMaxSize(),color=StudioBackground) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        val compactHeader=maxHeight<440.dp || LocalDensity.current.fontScale>=1.4f
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick={requestBack()},enabled=!busy,modifier=Modifier.heightIn(min=48.dp)) { Text("Atrás") }
                StudioBrand(Modifier.weight(1f))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                if(guideStep!=null) SetupProgress(guideStep)
                else if(!compactHeader) Text("Gestión de evento",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.semantics { heading() })
                if(!compactHeader) {
                    Text(settings.wheel.title,style=MaterialTheme.typography.titleMedium,color=StudioMuted,maxLines=2)
                    Text(ops.drawRules.mode.displayName()+" · "+if(ops.closed) "Cerrado" else "Abierto",style=MaterialTheme.typography.labelMedium,color=if(ops.closed) StudioGold else StudioTeal)
                }
                if(guideStep==null && compactHeader) StudioChoice("Sección",tab,OpsTab.entries.toList(),{it.title},{tab=it})
                else if(guideStep==null) Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
                    OpsTab.entries.chunked(2).forEach { group ->
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            group.forEach { item ->
                                FilterChip(selected=tab==item,onClick={tab=item},label={Text(item.title)},modifier=Modifier.weight(1f).heightIn(min=48.dp).testTag("ops-"+item.name))
                            }
                        }
                    }
                }
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(!compactHeader && archiveStatus.isNotBlank() && tab==OpsTab.BRAND) Text(archiveStatus,color=StudioGold,style=MaterialTheme.typography.bodySmall)
                if(!compactHeader && status.isNotBlank()) Text(status,style=MaterialTheme.typography.bodySmall,color=StudioGold,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite }.testTag("ops-status"))
            }
            LazyColumn(Modifier.weight(1f).widthIn(max=760.dp).fillMaxWidth().align(Alignment.CenterHorizontally).testTag("ops-list"),state=listState,contentPadding=PaddingValues(16.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if(compactHeader) item("compact-event-context") {
                    Text(settings.wheel.title,style=MaterialTheme.typography.titleMedium,color=StudioMuted,modifier=Modifier.semantics { heading() })
                    Text(ops.drawRules.mode.displayName()+" · "+if(ops.closed) "Cerrado" else "Abierto",color=StudioMuted)
                    if(status.isNotBlank()) Text(status,color=StudioGold,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite }.testTag("ops-status"))
                    if(archiveStatus.isNotBlank() && tab==OpsTab.BRAND) Text(archiveStatus,color=StudioGold)
                }
                if(guideStep==null && (tab==OpsTab.MODE || tab==OpsTab.WINNERS)) item("metrics") {
                    StudioCard("Resumen del evento") {
                        StudioPair({ m -> StudioMetric(ops.gifts.filterNot { it.retired }.sumOf { ops.stock(it).availableForDraw }.toString(),"Para sortear",m) },
                            { m -> StudioMetric(ops.participants.size.toString(),"Participantes",m) })
                        StudioPair({ m -> StudioMetric((ops.winners.filter { w -> w.round.status==RoundStatus.REVEALED && w.participantId!=null && w.prizeLabel!=null }.map { it.round.roundId }+
                                ops.deliveries.map { it.roundId }).distinct().size.toString(),"Adjudicados",m) },
                            { m -> StudioMetric(ops.deliveries.size.toString(),"Entregas",m) })
                    }
                }
                when(tab) {
                    OpsTab.MODE -> {
                        if(guideStep==SetupStep.MODE) item("guided-mode") {
                            ModeChoices(settings,ops,editable && ops.awaitingMixedPrize()==null,modeDraft,{modeDraft=it}) { command(EventCommand.SetDrawRules(it)) }
                        } else item("draw-mode") {
                            StudioCard("Modalidad de sorteo",ops.drawRules.mode.displayName()) {
                                Text(ops.drawRules.mode.description())
                                ops.drawRules.fixedPrize?.let { Text("Premio establecido: "+ops.resolvedPrizeLabel(it),color=StudioGold) }
                                Text("Registrados: "+ops.participants.size+" / "+participantLimit+" · Elegibles: "+eligible.size)
                                if(ops.drawRules.mode!=DrawMode.PRIZES) Text(if(ops.drawRules.excludeWinners) "Excluir ganadores: sí" else "Excluir ganadores: no")
                                if(ops.awaitingMixedPrize()!=null) Text("Hay un participante seleccionado. Completa el giro del premio antes de cambiar de modalidad.",color=StudioGold)
                                studioDrawBlock(ops,settings.wheel)?.let { reason -> Text(reason,color=StudioGold) }
                                if(!ops.closed && ops.drawRules.mode!=DrawMode.PRIZES && eligible.size<2) OutlinedButton(onClick={tab=OpsTab.PEOPLE},modifier=Modifier.fillMaxWidth().testTag("ops-mode-people")) { Text("Registrar participantes") }
                                Button(onClick={modeDialog=true},enabled=editable && ops.awaitingMixedPrize()==null,
                                    modifier=Modifier.fillMaxWidth().testTag("ops-change-mode")) { Text("Cambiar modalidad") }
                            }
                        }
                    }
                    OpsTab.GIFTS -> {
                        item("add") {
                            StudioCard("Premios y obsequios","Los obsequios retirados o agotados salen del próximo giro. Sus resultados y entregas se conservan.") {
                                val activeSlots=ops.prizeSegments(settings.wheel)
                                Text(activeSlots.size.toString()+" casillas elegibles para sortear",color=StudioTeal)
                                if(activeSlots.isNotEmpty()) Text(activeSlots.take(4).joinToString(" · ") { it.label }+if(activeSlots.size>4) " · y "+(activeSlots.size-4)+" más" else "",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                Text("El inventario es opcional. Si registras un obsequio, cada premio confirmado consume una unidad aunque todavía no se entregue. Las casillas sin inventario siguen siendo repetibles.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                if(editCasillas!=null) OutlinedButton(onClick=editCasillas,enabled=editable,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("setup-edit-wheel")) { Text("Diseño de casillas") }
                                if(guideStep==SetupStep.PRIZES && ops.setupIssue(SetupStep.PRIZES,settings.wheel)==SetupIssue.FIXED_PRIZE && chooseMode!=null) OutlinedButton(onClick=chooseMode,enabled=editable,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) { Text("Elegir otro premio establecido") }
                                Button(onClick={addGift=true},enabled=editable && ops.gifts.size<EventOperations.GIFT_LIMIT,
                                    modifier=Modifier.fillMaxWidth().testTag("ops-add-gift")) { Text("Agregar obsequio") }
                                OutlinedTextField(query,{query=it.take(60)},label={Text("Buscar obsequio")},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("ops-gift-search"))
                                StudioChoice("Estado de inventario",giftFilter,InventoryFilter.entries.toList(),{it.label},{giftFilter=it})
                                Text(filteredGifts.size.toString()+" obsequios encontrados",color=StudioMuted)
                            }
                        }
                        if(ops.gifts.isEmpty()) item("empty"){ Text("Todavía no hay obsequios registrados.",color=StudioMuted) }
                        if(ops.gifts.isNotEmpty() && filteredGifts.isEmpty()) item("empty-gift-filter") { Text("No hay obsequios con esta búsqueda o estado.",color=StudioMuted) }
                        items(filteredGifts,key={it.id}) { gift ->
                            PrizeCard(gift,ops,settings,editable,{editGift=gift},{pickPhoto(gift.id)},{retireGift=gift},{command(EventCommand.SetPhoto(gift.id,null))})
                        }
                    }
                    OpsTab.PEOPLE -> {
                        item("people-add") {
                            StudioCard("Participantes gratuitos","Registra únicamente un alias o nombre breve. Sin DNI, teléfono, correo ni pago.") {
                                Text("Registrados: "+ops.participants.size+" · Elegibles: "+eligible.size+if(ops.drawRules.mode==DrawMode.PRIZES) "" else " / 60",modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                                if(ops.drawRules.mode!=DrawMode.PRIZES) Text("Máximo 60 elegibles por giro; los números de todos se conservan.",color=StudioMuted)
                                else Text("Puedes omitir este paso si no necesitas registrar ganadores por nombre.",color=StudioMuted)
                                Button(onClick={addPerson=true},enabled=editable && ops.participants.size<participantLimit,
                                    modifier=Modifier.fillMaxWidth().testTag("ops-add-person")){ Text("Registrar participante") }
                                OutlinedButton(onClick={batchDialog=true},enabled=editable && ops.participants.size<participantLimit,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("ops-batch-add")) { Text("Pegar lista de nombres") }
                                OutlinedTextField(query,{query=it.take(60)},label={Text("Buscar por nombre o número")},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("ops-people-search"))
                            }
                        }
                        if(ops.participants.isEmpty()) item("empty-people"){ Text("No hay participantes.",color=StudioMuted) }
                        if(ops.participants.isNotEmpty() && filteredPeople.isEmpty()) item("no-people-match") { Text("No se encontraron participantes. Cambia el nombre o número de búsqueda.",color=StudioMuted) }
                        items(filteredPeople,key={it.person.id}) { entry ->
                            val person=entry.person
                            ParticipantCard(person,entry.ticket,person.id in eligible,person.id in confirmedWinners,
                                deliveryCounts[person.id] ?: 0,editable,{editPerson=person},{retirePerson=person})
                        }
                    }
                    OpsTab.DELIVERIES -> {
                        item("delivery-intro") {
                            StudioCard("Entregas del evento","Una entrega por ronda confirmada y obsequio registrado.") {
                                DeliverySummary(overview,ops.deliveries.size)
                                Text("Los premios sin inventario registrado se muestran para revisión, pero no admiten una entrega controlada hasta registrar su obsequio.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                                if(ops.closed) Text("Evento cerrado: registros solo para consulta.",color=StudioGold)
                                if(ops.participants.isEmpty()) Text("Registra primero un participante.",color=StudioGold)
                                OutlinedTextField(query,{query=it.take(60)},label={Text("Buscar premio, nombre o número")},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("ops-delivery-search"))
                                StudioChoice("Mostrar",deliveryFilter,listOf("Pendientes","Entregadas","Todas"),{it},{deliveryFilter=it})
                            }
                        }
                        if(deliveryFilter!="Entregadas") {
                            if(pendingDeliveries.isEmpty()) item("empty-pending"){ Text("No hay entregas pendientes que coincidan.",color=StudioMuted) }
                            items(pendingDeliveries,key={ "pending:"+it.roundId }) { round ->
                                val gift=overview.availableGift(round)
                                StudioCard(prizeOf(round) ?: round.label,"Ronda: "+round.roundId.take(12)) {
                                    Text(overview.participantDisplay(overview.participant(round)) ?: "Ganador sin asignar")
                                    Text(if(ops.giftForLabel(prizeOf(round))==null) "Sin obsequio registrado" else if(gift==null) "Sin stock físico para entregar" else "Pendiente de entrega",color=StudioGold)
                                    Button(onClick={deliveryRound=round},enabled=editable && gift!=null && ops.participants.isNotEmpty(),
                                        modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("ops-deliver-"+round.roundId)){ Text("Registrar entrega") }
                                }
                            }
                        }
                        if(deliveryFilter!="Pendientes") {
                            item("delivery-history"){ Text("Entregas guardadas · "+deliveredRows.size,style=MaterialTheme.typography.titleMedium) }
                            if(deliveredRows.isEmpty()) item("empty-delivered"){ Text("No hay entregas que coincidan.",color=StudioMuted) }
                            items(deliveredRows,key={ "delivered:"+it.roundId }) { delivery ->
                                StudioCard(delivery.resultLabel,"Ronda: "+delivery.roundId.take(12)) {
                                    Text("Entregado a: "+(overview.participantDisplay(delivery.participantId) ?: delivery.participantId))
                                    Text("Registro local confirmado",style=MaterialTheme.typography.bodySmall,color=StudioTeal)
                                }
                            }
                        }
                    }
                    OpsTab.WINNERS -> {
                        fun statusOf(r: RoundRecord)=overview.state(r).label
                        item("winners-search") {
                            StudioCard("Ganadores del evento","Adjudicar un resultado no equivale a entregar el premio.") {
                                OutlinedTextField(query,{query=it.take(60)},label={Text("Buscar premio, nombre o número")},
                                    singleLine=true,modifier=Modifier.fillMaxWidth().testTag("ops-winner-search"))
                                StudioChoice("Estado",winnerFilter,listOf("Todos","Sin asignar","Adjudicado","Entregado","Participante seleccionado","Recuperado","Pendiente"),{it},{winnerFilter=it})
                                Text("Resultados: "+rounds.size+" · Sin asignar: "+unassigned)
                                DeliverySummary(overview,ops.deliveries.size)
                            }
                        }
                        if(rounds.isEmpty()) item("no-results") { Text("Aún no hay giros registrados.",color=StudioMuted) }
                        if((rounds.isNotEmpty() || ops.deliveries.isNotEmpty()) && visibleRounds.isEmpty() && visibleLegacy.isEmpty()) item("no-winner-match") {
                            Text("No hay resultados con esta búsqueda. Cambia el texto o el estado.",color=StudioMuted)
                        }
                        items(visibleRounds,key={it.roundId}) { r ->
                            val participant=overview.participant(r)
                            WinnerCard(r,prizeOf(r) ?: r.label,statusOf(r),assigned[r.roundId],participant,
                                overview.participantDisplay(participant),editable,r.roundId in overview.candidateIds,{assignRound=r},{deliveryRound=r})
                        }
                        items(visibleLegacy,key={it.roundId}) { d ->
                            StudioCard(d.resultLabel,"Entrega histórica · "+d.roundId.take(12)) {
                                Text(overview.participantDisplay(d.participantId) ?: d.participantId)
                                Text("Entregado",color=StudioTeal)
                            }
                        }
                    }
                    OpsTab.BRAND -> {
                        item("branding") {
                            StudioCard("Identidad pública","Configura el organizador y los mensajes públicos. En modo participantes, los alias también se muestran en la rueda.") {
                                if(ops.branding.logoId!=null) AssetThumbnail(ops.branding.logoId,Modifier.fillMaxWidth().height(84.dp),description="Logotipo del evento")
                                Text(ops.branding.organizer.ifBlank { "Sin organizador" },style=MaterialTheme.typography.titleMedium)
                                if(ops.branding.sponsor.isNotBlank()) Text("Patrocina: "+ops.branding.sponsor)
                                if(ops.branding.welcome.isNotBlank()) Text(ops.branding.welcome,color=StudioMuted)
                                OutlinedButton(onClick={brandDialog=true},enabled=editable,modifier=Modifier.fillMaxWidth()) { Text("Editar mensajes") }
                                OutlinedButton(onClick={pickPhoto(null)},enabled=editable,modifier=Modifier.fillMaxWidth()) { Text("Cargar logotipo") }
                                if(ops.branding.logoId!=null) TextButton(onClick={command(EventCommand.Branding(ops.branding.copy(logoId=null)))},enabled=editable){ Text("Quitar logotipo") }
                            }
                        }
                        item("report") {
                            StudioCard("Reporte y cierre","Reporte CSV de stock, entregas, códigos de participantes y estado del evento. No exporta alias ni fotografías.") {
                                OutlinedButton(onClick=export,enabled=!busy,modifier=Modifier.fillMaxWidth().testTag("ops-report")){ Text("Exportar reporte CSV") }
                                Button(onClick={closeDialog=true},enabled=editable && ops.awaitingMixedPrize()==null,modifier=Modifier.fillMaxWidth().testTag("ops-close")){ Text("Cerrar evento") }
                                DeliverySummary(overview,ops.deliveries.size)
                                if(ops.closed && archive!=null) OutlinedButton(onClick={archiveDialog=true},enabled=!busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("ops-archive")) { Text("Archivar evento cifrado") }
                                Text(if(ops.closed) "El evento permanece disponible para consulta y exportación." else "El cierre bloquea nuevas rondas y operaciones. Completa las entregas antes de cerrar.",
                                    style=MaterialTheme.typography.bodySmall,color=StudioMuted)
                            }
                        }
                    }
                }
            }
            if(guideStep!=null) SetupNext(guideStep,ops.setupIssue(guideStep,settings.wheel),busy,guideNext,unsaved=modeDirty)
        }
        }
    }
    if(leaveModeDialog) ConfirmStudio("Descartar modalidad sin guardar","Se conservará la modalidad guardada. ¿Quieres salir de este paso?","Descartar",{leaveModeDialog=false},{leaveModeDialog=false;modeDraft=savedMode;back()})
    if(batchDialog) ParticipantBatchDialog(ops,{batchDialog=false},{command(it)},busy,status,operationRevision)
    if(modeDialog) DrawModeEditor(settings,ops,{modeDialog=false}) { rules ->
        modeDialog=false;command(EventCommand.SetDrawRules(rules))
    }
    if(addGift) GiftEditor(settings,ops,{addGift=false}) { gift -> addGift=false;command(EventCommand.AddGift(gift)) }
    if(addPerson) AliasDialog({addPerson=false},people=ops.participants) { alias ->
        addPerson=false;command(EventCommand.Register(FreeParticipant(UUID.randomUUID().toString(),alias)))
    }
    editGift?.let { gift ->
        EditGiftDialog(gift,ops.stock(gift),{editGift=null}) { label,quantity ->
            editGift=null;command(EventCommand.EditGift(gift.id,label,quantity))
        }
    }
    editPerson?.let { person ->
        AliasDialog({editPerson=null},initial=person.alias,people=ops.participants,exceptId=person.id) { alias ->
            editPerson=null;command(EventCommand.EditParticipant(person.id,alias))
        }
    }
    retireGift?.let { gift ->
        RetirementDialog(if(gift.retired) "Reactivar obsequio" else "Retirar obsequio",
            if(gift.retired) "Volverá a estar disponible en las casillas correspondientes." else "No volverá a salir en nuevos giros. Se conservan las entregas y se pueden completar adjudicaciones anteriores.",
            {retireGift=null}) { retireGift=null;command(EventCommand.SetGiftRetired(gift.id,!gift.retired)) }
    }
    retirePerson?.let { person ->
        RetirementDialog(if(person.retired) "Reactivar participante" else "Retirar participante",
            if(person.retired) "Conservará su número. Si ya ganó y está activa la exclusión, seguirá sin entrar al sorteo." else "No participará en nuevos giros. Se conservan su número, resultados y entregas.",
            {retirePerson=null}) { retirePerson=null;command(EventCommand.SetParticipantRetired(person.id,!person.retired)) }
    }
    deliveryRound?.let { round ->
        val gift=overview.availableGift(round)
        val assignedPerson=assigned[round.roundId]?.participantId
        if(gift!=null && ops.participants.isNotEmpty()) DeliveryEditor(round,gift,ops.participants,{deliveryRound=null},onlyId=assignedPerson) { person ->
            deliveryRound=null;command(EventCommand.Deliver(round.roundId,gift.id,person.id,System.currentTimeMillis()))
        }
    }
    assignRound?.let { r -> WinnerEditor("Registrar ganador",r.label,ops.participants,{assignRound=null}) { person ->
        assignRound=null;command(EventCommand.AssignWinner(r.roundId,person))
    } }
    if(brandDialog) BrandingEditor(ops.branding,{brandDialog=false}){value->brandDialog=false;command(EventCommand.Branding(value))}
    if(archiveDialog && archive!=null && ops.closed) SecureBackupDialog(false,{archiveDialog=false},{
        archiveDialog=false;archive(it)
    },archiveTitle=settings.wheel.title)
    if(closeDialog) CloseEventDialog(overview,{closeDialog=false}) {
        closeDialog=false;command(EventCommand.Close(System.currentTimeMillis()))
    }
}

internal fun DrawMode.displayName(): String=when(this) {
    DrawMode.PRIZES -> "Premios"
    DrawMode.PARTICIPANTS -> "Participantes"
    DrawMode.NUMBERS -> "Números gratuitos"
    DrawMode.MIXED -> "Mixta"
}
internal fun DrawMode.description(): String=when(this) {
    DrawMode.PRIZES -> "Gira por un premio; el organizador puede registrar al ganador."
    DrawMode.PARTICIPANTS -> "Una casilla por participante. El nombre o alias se mostrará públicamente en el escenario."
    DrawMode.NUMBERS -> "Una casilla por número gratuito asignado; la identidad se conserva en administración."
    DrawMode.MIXED -> "Dos giros vinculados: primero un participante por número, luego su premio."
}

@Composable
private fun DrawModeEditor(settings: ShowSettings,ops: EventOperations,close: ()->Unit,save: (DrawRules)->Unit) {
    val labels=ops.prizeSegments(settings.wheel).map { it.label }.distinct().filter {
        it.isNotBlank() && it==it.trim() && it.none(Char::isISOControl)
    }
    var mode by remember { mutableStateOf(ops.drawRules.mode) }
    var prize by remember { mutableStateOf(ops.drawRules.fixedPrize?.let(ops::resolvedPrizeLabel)?.takeIf { it in labels } ?: labels.firstOrNull().orEmpty()) }
    var exclude by remember { mutableStateOf(ops.drawRules.excludeWinners) }
    val fixed=mode==DrawMode.PARTICIPANTS || mode==DrawMode.NUMBERS
    val valid=!fixed || prize in labels
    AlertDialog(onDismissRequest=close,title={Text("Modalidad de sorteo gratuito")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            DrawMode.entries.forEach { option ->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(selected=mode==option,onClick={mode=option},modifier=Modifier.testTag("draw-mode-"+option.name))
                    Text(option.displayName())
                }
            }
            Text(mode.description(),style=MaterialTheme.typography.bodyMedium)
            if(fixed && labels.isNotEmpty()) StudioChoice("Premio establecido",prize,labels,{it},{prize=it})
            if(mode!=DrawMode.PRIZES) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(checked=exclude,onCheckedChange={exclude=it},modifier=Modifier.testTag("ops-exclude-winners"))
                    Text("Excluir ganadores")
                }
                Text("Cada giro admite de 2 a 60 elegibles. Si solo queda uno, se bloquea el giro. En modo mixto se excluye al recibir un premio confirmado.",color=StudioMuted)
            }
            if(!valid) Text("Selecciona un premio activo.",color=StudioGold)
        }
    },confirmButton={TextButton(onClick={save(DrawRules(mode,if(fixed) prize else null,exclude))},
        enabled=valid,modifier=Modifier.testTag("ops-confirm-mode")){Text("Guardar modalidad")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
internal fun WinnerEditor(title: String,subtitle: String,people: List<FreeParticipant>,close: ()->Unit,save: (FreeParticipant)->Unit) {
    var search by remember { mutableStateOf("") }
    var personId by remember { mutableStateOf<String?>(null) }
    var alias by remember { mutableStateOf("") }
    val directory=remember(people) { ParticipantDirectory(people) }
    val matches=remember(directory,search) { directory.find(search,includeRetired=false) }
    val person=directory.entry(personId)?.person?.takeUnless { it.retired }
    val newAlias=alias.trim()
    val duplicates=remember(directory,newAlias) { directory.duplicates(newAlias) }
    var accepted by remember(newAlias,duplicates) { mutableStateOf(false) }
    val canCreate=newAlias.isNotBlank() && people.size<EventOperations.PARTICIPANT_LIMIT && (duplicates.isEmpty() || accepted)
    AlertDialog(onDismissRequest=close,title={Text(title)},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(subtitle,style=MaterialTheme.typography.titleMedium)
            Text("Selecciona una persona existente por su número permanente o registra un nuevo nombre.")
            if(people.isNotEmpty()) {
                OutlinedTextField(search,{search=it.take(60);personId=null},label={Text("Buscar nombre o número")},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("ops-winner-person-search"))
                StudioChoice("Participante",personId,listOf<String?>(null)+matches.take(30).map { it.person.id },
                    { id -> directory.entry(id)?.display ?: "Nuevo participante" },{personId=it;alias=""})
                if(matches.size>30) Text("Refina la búsqueda con el número permanente.",style=MaterialTheme.typography.bodySmall)
            }
            if(person==null) {
                OutlinedTextField(alias,{alias=it.filterNot(Char::isISOControl).take(60)},
                    label={Text("Nombre o alias")},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("ops-winner-alias"))
                DuplicateNameWarning(duplicates,accepted,{accepted=it})
            } else Text("Número permanente: "+directory.entry(person.id)?.number,color=StudioTeal)
        }
    },confirmButton={TextButton(onClick={save(person ?: FreeParticipant(UUID.randomUUID().toString(),newAlias))},
        enabled=person?.let { p -> matches.any { it.person.id==p.id } }==true || (person==null && canCreate),
        modifier=Modifier.heightIn(min=48.dp).testTag("ops-confirm-winner")){Text("Confirmar")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
private fun GiftEditor(settings: ShowSettings,ops: EventOperations,close: ()->Unit,save: (EventGift)->Unit) {
    val labels=settings.wheel.segments.map { it.label }.distinct().filter { label ->
        label==label.trim() && label.none { it.isISOControl() } && ops.gifts.none { it.matches(label) }
    }
    var label by remember { mutableStateOf(labels.firstOrNull().orEmpty()) }
    var quantity by remember { mutableStateOf("1") }
    val count=quantity.toIntOrNull()
    AlertDialog(onDismissRequest=close,title={Text("Nuevo obsequio")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(labels.isEmpty()) Text("No hay etiquetas válidas sin un obsequio registrado.")
            else StudioChoice("Etiqueta de la rueda",label,labels,{it},{label=it})
            OutlinedTextField(quantity,{quantity=it.filter(Char::isDigit).take(5)},label={Text("Cantidad total")},
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,modifier=Modifier.fillMaxWidth().testTag("ops-gift-quantity"))
            Text("Se contabilizarán también los premios anteriores con esta etiqueta. Podrás agregar una foto predeterminada después de guardar.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
        }
    },confirmButton={TextButton(onClick={save(EventGift(UUID.randomUUID().toString(),label,checkNotNull(count)))},
        enabled=label in labels && count!=null && count in 1..10000,modifier=Modifier.testTag("ops-confirm-gift")){Text("Guardar")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
private fun EditGiftDialog(gift: EventGift,stock: PrizeStock,close: ()->Unit,save: (String,Int)->Unit) {
    var label by remember(gift.id) { mutableStateOf(gift.label) }
    var quantity by remember(gift.id) { mutableStateOf(gift.quantity.toString()) }
    val count=quantity.toIntOrNull()
    AlertDialog(onDismissRequest=close,title={Text("Editar obsequio")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(label,{label=it.filterNot(Char::isISOControl).take(40)},label={Text("Nombre del obsequio")},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("ops-edit-gift-label"))
            Text("Comprometidas: "+stock.committed+" · Entregadas: "+stock.delivered+". El total no puede reducir compromisos existentes. Si hay faltantes históricos, puedes reponerlos en varios pasos. Se conservan las etiquetas anteriores.")
            OutlinedTextField(quantity,{quantity=it.filter(Char::isDigit).take(5)},label={Text("Cantidad total")},
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,modifier=Modifier.fillMaxWidth())
        }
    },confirmButton={TextButton(onClick={save(label.trim(),checkNotNull(count))},enabled=label.isNotBlank() && count!=null && count in stock.minimumQuantity..10000,
        modifier=Modifier.testTag("ops-save-gift")){Text("Guardar")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
internal fun AliasDialog(close: ()->Unit,initial: String="",people: List<FreeParticipant> = emptyList(),exceptId: String?=null,save: (String)->Unit) {
    var alias by remember(initial) { mutableStateOf(initial) }
    val directory=remember(people) { ParticipantDirectory(people) }
    val duplicates=remember(directory,alias,exceptId) { directory.duplicates(alias,exceptId) }
    var accepted by remember(alias,duplicates) { mutableStateOf(false) }
    AlertDialog(onDismissRequest=close,title={Text(if(initial.isEmpty()) "Participante gratuito" else "Editar participante")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(alias,{alias=it.filterNot(Char::isISOControl).take(60)},label={Text("Alias o nombre breve")},singleLine=true,
                modifier=Modifier.fillMaxWidth().testTag("ops-alias"))
            DuplicateNameWarning(duplicates,accepted,{accepted=it})
        }
    },confirmButton={TextButton(onClick={save(alias.trim())},enabled=alias.isNotBlank() && (duplicates.isEmpty() || accepted),modifier=Modifier.heightIn(min=48.dp).testTag("ops-confirm-person")){Text(if(initial.isEmpty()) "Registrar" else "Guardar")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
private fun RetirementDialog(title: String,detail: String,close: ()->Unit,confirm: ()->Unit) {
    AlertDialog(onDismissRequest=close,title={Text(title)},text={Text(detail)},
        confirmButton={TextButton(onClick=confirm,modifier=Modifier.testTag("ops-confirm-retirement")){Text("Confirmar")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
private fun DeliveryEditor(round: RoundRecord,gift: EventGift,people: List<FreeParticipant>,close: ()->Unit,onlyId: String?=null,save: (FreeParticipant)->Unit) {
    var personId by remember(round.roundId,onlyId) { mutableStateOf(onlyId) }
    var search by remember { mutableStateOf("") }
    val directory=remember(people) { ParticipantDirectory(people) }
    val matches=remember(directory,search,onlyId) { directory.find(search,onlyId=onlyId) }
    val selected=matches.firstOrNull { it.person.id==personId }
    AlertDialog(onDismissRequest=close,title={Text("Confirmar entrega")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("Resultado: "+round.label+" · Obsequio: "+gift.label)
            Text("Selecciona a quien recibió físicamente el obsequio.",style=MaterialTheme.typography.bodySmall,color=StudioMuted)
            if(onlyId!=null) Text("Ganador: "+(directory.entry(onlyId)?.display ?: "No disponible"),color=StudioGold)
            else {
                OutlinedTextField(search,{search=it.take(60);personId=null},label={Text("Buscar nombre o número")},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("ops-delivery-person-search"))
                StudioChoice("Participante",personId,listOf<String?>(null)+matches.take(30).map { it.person.id },
                    { id -> directory.entry(id)?.display ?: "Seleccionar" },{personId=it})
                if(matches.size>30) Text("Refina la búsqueda por número permanente.",style=MaterialTheme.typography.bodySmall)
            }
            if(selected==null) Text("Selecciona un participante registrado.")
        }
    },confirmButton={TextButton(onClick={save(checkNotNull(selected).person)},enabled=selected!=null,modifier=Modifier.heightIn(min=48.dp).testTag("ops-confirm-delivery")){Text("Confirmar entrega")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
private fun BrandingEditor(initial: EventBranding,close: ()->Unit,save: (EventBranding)->Unit) {
    var organizer by remember { mutableStateOf(initial.organizer) }
    var sponsor by remember { mutableStateOf(initial.sponsor) }
    var welcome by remember { mutableStateOf(initial.welcome) }
    AlertDialog(onDismissRequest=close,title={Text("Identidad del evento")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(organizer,{organizer=it.filterNot(Char::isISOControl).take(60)},label={Text("Organizador")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(sponsor,{sponsor=it.filterNot(Char::isISOControl).take(60)},label={Text("Patrocinador")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(welcome,{welcome=it.filterNot(Char::isISOControl).take(100)},label={Text("Bienvenida")},modifier=Modifier.fillMaxWidth())
        }
    },confirmButton={TextButton(onClick={save(EventBranding(organizer.trim(),sponsor.trim(),welcome.trim(),initial.logoId))}){Text("Guardar")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}
