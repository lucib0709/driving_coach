package ro.drivingcoach.feature.garage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ro.drivingcoach.core.application.DriverOutcome
import ro.drivingcoach.core.application.SaveOutcome
import ro.drivingcoach.core.application.SupportLabel
import ro.drivingcoach.core.application.VehicleDraft
import ro.drivingcoach.core.domain.Garage
import ro.drivingcoach.core.domain.Powertrain
import ro.drivingcoach.core.domain.VehicleDefinition
import ro.drivingcoach.core.domain.VehicleInstance

// The whole garage is one lazy list tagged "catalog", so every seed can be reached by scrolling to its ID.
@Composable
fun GarageScreen(
    store: GarageStore,
    modifier: Modifier = Modifier,
    openConnection: () -> Unit,
) {
    val state by store.state.collectAsState()
    var editingCatalogId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingVehicleId by rememberSaveable { mutableStateOf<String?>(null) }
    var transitionNeeded by rememberSaveable { mutableStateOf(false) }
    var outcomeMessage by remember { mutableStateOf<Int?>(null) }
    var driverName by rememberSaveable { mutableStateOf("") }
    var driverConsent by rememberSaveable { mutableStateOf(false) }
    var driverMessage by remember { mutableStateOf<Int?>(null) }

    val garage = state.garage
    val editingVehicle = garage?.vehicles?.firstOrNull { it.id.value == editingVehicleId }
    val editingDefinition =
        when {
            editingVehicle != null -> state.catalog.firstOrNull { it.id == editingVehicle.catalogId }
            editingCatalogId != null -> state.catalog.firstOrNull { it.id == editingCatalogId }
            else -> null
        }

    val draft = remember(editingVehicleId, editingCatalogId) { DraftFields(editingVehicle) }

    LazyColumn(
        modifier = modifier.testTag("catalog"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Heading(stringResource(R.string.garage_title)) }
        when {
            !state.loaded -> item { CircularProgressIndicator() }
            state.catalogError -> item { Text(stringResource(R.string.catalog_unavailable)) }
            garage != null -> {
                item { SectionTitle(stringResource(R.string.your_vehicles)) }
                if (garage.vehicles.isEmpty()) {
                    item { Text(stringResource(R.string.no_vehicles)) }
                }
                val duplicates = store.duplicateNicknames(garage)
                items(garage.vehicles, key = { "owned-${it.id.value}" }) { vehicle ->
                    val definition = state.catalog.firstOrNull { it.id == vehicle.catalogId }
                    OwnedCard(
                        vehicle = vehicle,
                        definition = definition,
                        selected = garage.selection.vehicleId == vehicle.id,
                        duplicate = vehicle.nickname?.lowercase()?.let { it in duplicates } == true,
                        onSelect = { store.select(vehicle.id) },
                        onEdit = {
                            editingVehicleId = vehicle.id.value
                            editingCatalogId = null
                            transitionNeeded = false
                            outcomeMessage = null
                        },
                    )
                }
                if (garage.selection.vehicleId != null) {
                    item {
                        IdentityPanel(
                            confirmed = state.confirmedVehicle == garage.selection.vehicleId,
                            ready = store.adapterSetupReady(),
                            onConfirm = { store.confirmIdentity() },
                            onAdapterSetup = openConnection,
                        )
                    }
                }
                // Drivers only matter once a vehicle exists. Keeping the section out of an empty garage also keeps
                // the first "Add a vehicle" heading near the top of the list.
                if (garage.vehicles.isNotEmpty()) {
                    driverSection(
                        garage = garage,
                        name = driverName,
                        consent = driverConsent,
                        message = driverMessage,
                        onName = { driverName = it },
                        onConsent = { driverConsent = it },
                        onSelect = { store.selectDriver(it) },
                        onRevoke = { store.revokeDriver(it) },
                        onAdd = {
                            store.addDriver(driverName, driverConsent) { outcome ->
                                when (outcome) {
                                    is DriverOutcome.Saved -> {
                                        driverName = ""
                                        driverConsent = false
                                        driverMessage = null
                                    }
                                    DriverOutcome.NeedsConsent -> driverMessage = R.string.driver_consent_required
                                    is DriverOutcome.Rejected -> driverMessage = R.string.driver_save_failed
                                }
                            }
                        },
                    )
                }
            }
        }

        if (state.loaded && !state.catalogError) {
            item { SectionTitle(stringResource(R.string.add_vehicle)) }
            item { Text(stringResource(R.string.catalog_note), style = MaterialTheme.typography.bodySmall) }
            if (editingDefinition != null) {
                vehicleEditor(
                    definition = editingDefinition,
                    existing = editingVehicle,
                    draft = draft,
                    needsTransition = transitionNeeded,
                    message = outcomeMessage,
                    onSave = { vehicleDraft, privacy ->
                        store.save(editingVehicle?.id, vehicleDraft, privacy) { outcome ->
                            when (outcome) {
                                is SaveOutcome.Saved -> {
                                    editingVehicleId = null
                                    editingCatalogId = null
                                    transitionNeeded = false
                                    outcomeMessage = null
                                }
                                is SaveOutcome.NeedsTransitionConfirmation -> {
                                    transitionNeeded = true
                                    outcomeMessage = null
                                }
                                is SaveOutcome.NeedsPrivacyConsent -> outcomeMessage = R.string.privacy_required
                                is SaveOutcome.Rejected -> outcomeMessage = R.string.save_failed
                            }
                        }
                    },
                    onCancel = {
                        editingVehicleId = null
                        editingCatalogId = null
                        transitionNeeded = false
                        outcomeMessage = null
                    },
                )
            }
            items(state.catalog, key = { it.id }) { definition ->
                CatalogCard(
                    definition = definition,
                    label = store.support(definition),
                    onOpen = {
                        editingCatalogId = definition.id
                        editingVehicleId = null
                        transitionNeeded = false
                        outcomeMessage = null
                    },
                )
            }
        }
    }
}

private fun LazyListScope.driverSection(
    garage: Garage,
    name: String,
    consent: Boolean,
    message: Int?,
    onName: (String) -> Unit,
    onConsent: (Boolean) -> Unit,
    onSelect: (String?) -> Unit,
    onRevoke: (String) -> Unit,
    onAdd: () -> Unit,
) {
    item(key = "drivers-title") { SectionTitle(stringResource(R.string.drivers)) }
    item(key = "drivers-note") { Text(stringResource(R.string.drivers_note), style = MaterialTheme.typography.bodySmall) }
    val active = garage.drivers.filter { it.consentActive }
    if (active.isEmpty()) item(key = "drivers-none") { Text(stringResource(R.string.no_drivers)) }
    items(active, key = { "driver-${it.id}" }) { driver ->
        val selected = garage.selection.driverId == driver.id
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("driver-${driver.id}"),
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(driver.nickname, style = MaterialTheme.typography.titleMedium)
                if (selected) Text(stringResource(R.string.selected), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selected) {
                        OutlinedButton(onClick = { onSelect(null) }, modifier = Modifier.testTag("driver-clear")) {
                            Text(stringResource(R.string.driver_clear))
                        }
                    } else {
                        Button(onClick = { onSelect(driver.id) }, modifier = Modifier.testTag("driver-select-${driver.id}")) {
                            Text(stringResource(R.string.driver_select))
                        }
                    }
                    OutlinedButton(onClick = { onRevoke(driver.id) }, modifier = Modifier.testTag("driver-revoke-${driver.id}")) {
                        Text(stringResource(R.string.driver_revoke))
                    }
                }
            }
        }
    }
    item(key = "driver-name") {
        OutlinedTextField(
            name,
            onName,
            label = { Text(stringResource(R.string.driver_nickname)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("driver-name").semantics(mergeDescendants = true) {},
        )
    }
    item(key = "driver-consent") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = consent, onCheckedChange = onConsent, modifier = Modifier.testTag("driver-consent"))
            Text(stringResource(R.string.driver_consent), style = MaterialTheme.typography.bodySmall)
        }
    }
    message?.let { item(key = "driver-message") { Text(stringResource(it)) } }
    item(key = "driver-add") {
        Button(onClick = onAdd, modifier = Modifier.testTag("driver-add")) { Text(stringResource(R.string.driver_add)) }
    }
}

@Composable
private fun Heading(label: String) {
    Text(label, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
}

@Composable
private fun SectionTitle(label: String) {
    Text(label, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun OwnedCard(
    vehicle: VehicleInstance,
    definition: VehicleDefinition?,
    selected: Boolean,
    duplicate: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
) {
    Surface(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth().testTag("owned-${vehicle.id.value}"),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(vehicle.nickname ?: titleOf(definition), style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(
                    vehicle.modelYear?.toString(),
                    vehicle.engineCode ?: stringResource(R.string.engine_unknown),
                ).joinToString("  ·  "),
            )
            if (selected) Text(stringResource(R.string.selected), style = MaterialTheme.typography.labelMedium)
            if (duplicate) Text(stringResource(R.string.duplicate_nickname), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("edit-${vehicle.id.value}")) {
                Text(stringResource(R.string.edit))
            }
        }
    }
}

@Composable
private fun CatalogCard(
    definition: VehicleDefinition,
    label: SupportLabel,
    onOpen: () -> Unit,
) {
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().testTag(definition.id),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(titleOf(definition), style = MaterialTheme.typography.titleMedium)
            if (!definition.generic) {
                Text(listOfNotNull(definition.year?.toString(), definition.engine).joinToString("  ·  "))
            }
            Text(supportText(label), style = MaterialTheme.typography.labelMedium)
            if (definition.powertrain == Powertrain.ELECTRIC) {
                Text(stringResource(R.string.spring_note), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun IdentityPanel(
    confirmed: Boolean,
    ready: Boolean,
    onConfirm: () -> Unit,
    onAdapterSetup: () -> Unit,
) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (confirmed) {
            Text(stringResource(R.string.identity_confirmed), style = MaterialTheme.typography.labelLarge)
        } else {
            Text(stringResource(R.string.identity_prompt))
            Button(onClick = onConfirm, modifier = Modifier.testTag("confirm-identity")) {
                Text(stringResource(R.string.confirm_identity))
            }
        }
        if (ready) {
            OutlinedButton(onClick = onAdapterSetup, modifier = Modifier.testTag("adapter-setup")) {
                Text(stringResource(R.string.adapter_setup))
            }
        }
    }
}

// Editor fields are hoisted so the save action reads every value, while each control is its own lazy item.
// A single tall item would put the save and cancel buttons outside the visible list area.
class DraftFields(
    existing: VehicleInstance?,
) {
    var market by mutableStateOf(existing?.market.orEmpty())
    var generation by mutableStateOf(existing?.generation.orEmpty())
    var year by mutableStateOf(existing?.modelYear?.toString().orEmpty())
    var engineCode by mutableStateOf(existing?.engineCode.orEmpty())
    var nickname by mutableStateOf(existing?.nickname.orEmpty())
    var privacy by mutableStateOf(false)
    var transitionAck by mutableStateOf(false)
}

private fun LazyListScope.vehicleEditor(
    definition: VehicleDefinition,
    existing: VehicleInstance?,
    draft: DraftFields,
    needsTransition: Boolean,
    message: Int?,
    onSave: (VehicleDraft, Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    item(key = "editor-title") {
        Column(Modifier.testTag("editor")) {
            Text(titleOf(definition), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.editor_title), style = MaterialTheme.typography.labelLarge)
        }
    }
    item(key = "editor-market") {
        OutlinedTextField(draft.market, {
            draft.market = it
        }, label = {
            Text(stringResource(R.string.field_market))
        }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("market").semantics(mergeDescendants = true) {})
    }
    item(key = "editor-generation") {
        OutlinedTextField(draft.generation, {
            draft.generation = it
        }, label = {
            Text(
                stringResource(R.string.field_generation),
            )
        }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("generation").semantics(mergeDescendants = true) {})
    }
    item(key = "editor-year") {
        val parsedYear = draft.year.trim().toIntOrNull()
        val yearValid = draft.year.trim().isEmpty() || (parsedYear != null && parsedYear in 1886..2100)
        Column {
            OutlinedTextField(
                draft.year,
                { draft.year = it },
                label = { Text(stringResource(R.string.field_year)) },
                singleLine = true,
                isError = !yearValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("year").semantics(mergeDescendants = true) {},
            )
            if (!yearValid) Text(stringResource(R.string.year_invalid), style = MaterialTheme.typography.bodySmall)
        }
    }
    item(key = "editor-engine") {
        OutlinedTextField(draft.engineCode, {
            draft.engineCode = it
        }, label = {
            Text(stringResource(R.string.field_engine_code))
        }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("engine-code").semantics(mergeDescendants = true) {})
    }
    item(key = "editor-nickname") {
        OutlinedTextField(draft.nickname, {
            draft.nickname = it
        }, label = {
            Text(
                stringResource(R.string.field_nickname),
            )
        }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("nickname").semantics(mergeDescendants = true) {})
    }
    item(key = "editor-privacy") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = draft.privacy, onCheckedChange = { draft.privacy = it }, modifier = Modifier.testTag("privacy"))
            Text(stringResource(R.string.privacy_consent), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (needsTransition) {
        item(key = "editor-transition") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = draft.transitionAck,
                    onCheckedChange = { draft.transitionAck = it },
                    modifier = Modifier.testTag("transition"),
                )
                Text(stringResource(R.string.transition_confirm), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    message?.let { resId ->
        item(key = "editor-message") { Text(stringResource(resId)) }
    }
    item(key = "editor-actions") {
        val parsedYear = draft.year.trim().toIntOrNull()
        val yearValid = draft.year.trim().isEmpty() || (parsedYear != null && parsedYear in 1886..2100)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    onSave(
                        VehicleDraft(
                            catalogId = existing?.catalogId ?: definition.id,
                            market = draft.market,
                            generation = draft.generation,
                            modelYear = parsedYear,
                            engineCode = draft.engineCode,
                            nickname = draft.nickname,
                            transitionYearConfirmed = draft.transitionAck,
                        ),
                        draft.privacy,
                    )
                },
                enabled = yearValid,
                modifier = Modifier.testTag("save"),
            ) { Text(stringResource(R.string.save)) }
            OutlinedButton(onClick = onCancel, modifier = Modifier.testTag("cancel")) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun titleOf(definition: VehicleDefinition?): String =
    when {
        definition == null -> stringResource(R.string.generic_name)
        definition.generic -> stringResource(R.string.generic_name)
        else -> listOfNotNull(definition.make, definition.model, definition.generation).joinToString(" ")
    }

@Composable
private fun supportText(label: SupportLabel): String =
    when (label) {
        SupportLabel.UNVERIFIED_PROFILE -> stringResource(R.string.unverified_profile)
        SupportLabel.UNKNOWN_CAPABILITY -> stringResource(R.string.unknown_capability)
        SupportLabel.NOT_APPLICABLE_POWERTRAIN -> stringResource(R.string.inapplicable_powertrain)
    }
