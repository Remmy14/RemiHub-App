package com.alex.remihub.adventures

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.google.gson.JsonObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

private val mealKinds = listOf("breakfast", "lunch", "dinner")
private val dayFormat = DateTimeFormatter.ofPattern("EEE, MMM d")
private fun dayLabel(day: String): String = runCatching { LocalDate.parse(day).format(dayFormat) }.getOrDefault(day)
private fun amount(quantity: String?, unit: String?) = listOfNotNull(quantity?.takeIf(String::isNotBlank), unit?.takeIf(String::isNotBlank)).joinToString(" ")
private fun validQuantity(text: String) = text.isBlank() || runCatching { BigDecimal(text).let { it > BigDecimal.ZERO && it <= BigDecimal("999999999") } }.getOrDefault(false)
private fun ingredientSpecs(rows: List<IngredientRow>) = rows.map { mapOf("ingredient_id" to it.id,
    "quantity" to it.quantity.trim().ifBlank { null }, "unit" to it.unit.trim().ifBlank { null }) }
private data class IngredientRow(val id: String, val name: String, val category: String?, val quantity: String = "", val unit: String = "")
private data class MealTarget(val day: String, val type: String)
private data class Destination(val meal: PlannedMeal, val copy: Boolean)

@Composable
internal fun MealsSection(state: AdventuresUiState, model: AdventuresViewModel) {
    val trip = state.trip ?: return
    val canEdit = state.canEditTrip()
    var picker by remember(trip.id) { mutableStateOf<MealTarget?>(null) }
    var editingMeal by remember(trip.id) { mutableStateOf<Meal?>(null) }
    var creatingMeal by remember(trip.id) { mutableStateOf(false) }
    var createTarget by remember(trip.id) { mutableStateOf<MealTarget?>(null) }
    var editingPlanned by remember(trip.id) { mutableStateOf<PlannedMeal?>(null) }
    var destination by remember(trip.id) { mutableStateOf<Destination?>(null) }
    var confirmDeleteMeal by remember(trip.id) { mutableStateOf<Meal?>(null) }
    var confirmDeletePlanned by remember(trip.id) { mutableStateOf<PlannedMeal?>(null) }
    var sourcePicker by remember(trip.id) { mutableStateOf(false) }
    var groceryEditor by remember(trip.id) { mutableStateOf<GroceryItem?>(null) }
    var addingGrocery by remember(trip.id) { mutableStateOf(false) }
    var ingredientEditor by remember(trip.id) { mutableStateOf<Ingredient?>(null) }
    var addingIngredient by remember(trip.id) { mutableStateOf(false) }
    var confirmIngredient by remember(trip.id) { mutableStateOf<Ingredient?>(null) }
    var search by remember(trip.id) { mutableStateOf("") }
    var favoriteOnly by remember(trip.id) { mutableStateOf(false) }
    var typeFilter by remember(trip.id) { mutableStateOf<String?>(null) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, trip.id, state.mealSection) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) model.refreshMeals(search, favoriteOnly, typeFilter) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Meal Plan", "Grocery List", "Meal Library").forEachIndexed { index, title ->
                FilterChip(selected = state.mealSection == index, onClick = { model.setMealSection(index) }, label = { Text(title) })
            }
        }
        state.mealsError?.let { error -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(error, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { model.refreshMeals(search, favoriteOnly, typeFilter) }) { Text("Retry") }
        } }
        if (state.mealsLoading || state.ingredientsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        when (state.mealSection) {
            0 -> MealPlanSection(state, model, canEdit,
                onPick = { picker = it }, onEdit = { editingPlanned = it },
                onMove = { destination = Destination(it, false) }, onCopy = { destination = Destination(it, true) },
                onRemove = { confirmDeletePlanned = it }, onCopyPlan = { sourcePicker = true })
            1 -> GrocerySection(state, model, canEdit,
                onAdd = { addingGrocery = true }, onEdit = { groceryEditor = it })
            2 -> MealLibrarySection(state, model, canEdit, search, favoriteOnly, typeFilter,
                onSearch = { if (search != it) { search = it; model.invalidateLibraryMealSearch() } },
                onFavoriteFilter = { if (favoriteOnly != it) { favoriteOnly = it; model.invalidateLibraryMealSearch() } },
                onTypeFilter = { if (typeFilter != it) { typeFilter = it; model.invalidateLibraryMealSearch() } },
                onCreate = { creatingMeal = true; editingMeal = null; createTarget = null },
                onEdit = { editingMeal = it; creatingMeal = true; createTarget = null },
                onRemove = { confirmDeleteMeal = it },
                onAddIngredient = { addingIngredient = true }, onEditIngredient = { ingredientEditor = it },
                onRemoveIngredient = { confirmIngredient = it })
        }
    }
    LaunchedEffect(search, favoriteOnly, typeFilter, state.mealSection) {
        if (state.mealSection == 2) { delay(200); model.searchMeals(search.trim(), favoriteOnly, typeFilter) }
    }
    picker?.let { target -> MealPicker(state, model, target, onDismiss = { picker = null },
        onCreate = { picker = null; createTarget = target; editingMeal = null; creatingMeal = true }) }
    if (creatingMeal && canEdit) MealEditor(editingMeal, createTarget?.type, model, onDismiss = { creatingMeal = false; createTarget = null }) { body ->
        val target = createTarget
        model.mealAction(onSuccess = { creatingMeal = false; createTarget = null }) {
            val meal = if (editingMeal == null) createMeal(body) else editMeal(editingMeal!!.id, body)
            if (target != null) addPlannedMeal(trip.id, meal.id, target.day, target.type)
        }
    }
    editingPlanned?.takeIf { canEdit }?.let { planned -> PlannedEditor(planned, model, onDismiss = { editingPlanned = null }) { body ->
        model.mealAction(onSuccess = { editingPlanned = null }) { editPlannedMeal(trip.id, planned.id, body) }
    } }
    destination?.takeIf { canEdit }?.let { choice -> DestinationEditor(choice, state.mealPlan?.days.orEmpty(), onDismiss = { destination = null }) { target ->
        model.mealAction(onSuccess = { destination = null }) {
            if (choice.copy) copyPlannedMeal(trip.id, choice.meal.id, target.day, target.type)
            else editPlannedMeal(trip.id, choice.meal.id, patch("meal_date" to target.day, "meal_type" to target.type))
        }
    } }
    confirmDeletePlanned?.takeIf { canEdit }?.let { meal -> AlertDialog(onDismissRequest = { confirmDeletePlanned = null },
        title = { Text("Remove planned dish?") }, text = { Text(meal.name) },
        confirmButton = { TextButton(onClick = { model.mealAction(onSuccess = { confirmDeletePlanned = null }) { deletePlannedMeal(trip.id, meal.id) } }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmDeletePlanned = null }) { Text("Cancel") } }) }
    confirmDeleteMeal?.takeIf { canEdit }?.let { meal -> AlertDialog(onDismissRequest = { confirmDeleteMeal = null },
        title = { Text("Remove meal from library?") }, text = { Text(meal.name) },
        confirmButton = { TextButton(onClick = { model.mealAction(onSuccess = { confirmDeleteMeal = null }) { deleteMeal(meal.id) } }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmDeleteMeal = null }) { Text("Cancel") } }) }
    if (sourcePicker && canEdit) AlertDialog(onDismissRequest = { sourcePicker = false }, title = { Text("Copy a previous plan") },
        text = { LazyColumn(Modifier.heightIn(max = 320.dp)) {
            if (state.mealSourceTrips.isEmpty()) item { Text("No dated adventures available to copy.") }
            items(state.mealSourceTrips, key = { it.trip.id }) { source ->
            TextButton(onClick = { model.mealAction(onSuccess = { sourcePicker = false }) { copyMealPlan(trip.id, source.trip.id) } }) {
                Text("${source.trip.title} · ${source.startDate}")
            }
        } } }, confirmButton = { TextButton(onClick = { sourcePicker = false }) { Text("Close") } })
    if ((addingGrocery || groceryEditor != null) && canEdit) GroceryEditor(groceryEditor, onDismiss = { addingGrocery = false; groceryEditor = null }) { body ->
        model.mealAction(onSuccess = { addingGrocery = false; groceryEditor = null }) {
            if (groceryEditor == null) addGrocery(trip.id, body) else editGrocery(trip.id, groceryEditor!!.id, body)
        }
    }
    if ((addingIngredient || ingredientEditor != null) && canEdit) IngredientEditor(ingredientEditor,
        onDismiss = { addingIngredient = false; ingredientEditor = null }) { body ->
        model.mealAction(onSuccess = { addingIngredient = false; ingredientEditor = null }) {
            if (ingredientEditor == null) createIngredient(body) else editIngredient(ingredientEditor!!.id, body)
        }
    }
    confirmIngredient?.takeIf { canEdit }?.let { item -> AlertDialog(onDismissRequest = { confirmIngredient = null },
        title = { Text("Remove ingredient?") }, text = { Text(item.name) },
        confirmButton = { TextButton(onClick = { model.mealAction(onSuccess = { confirmIngredient = null }) { deleteIngredient(item.id) } }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmIngredient = null }) { Text("Cancel") } }) }
}

@Composable
private fun MealPlanSection(state: AdventuresUiState, model: AdventuresViewModel, canEdit: Boolean,
    onPick: (MealTarget) -> Unit, onEdit: (PlannedMeal) -> Unit, onMove: (PlannedMeal) -> Unit,
    onCopy: (PlannedMeal) -> Unit, onRemove: (PlannedMeal) -> Unit, onCopyPlan: () -> Unit) {
    val trip = state.trip ?: return
    val plan = state.mealPlan
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Meal Plan", style = MaterialTheme.typography.titleLarge)
            if (canEdit) TextButton(onClick = onCopyPlan, enabled = !state.busy) { Text("Copy plan") }
        } }
        if (plan == null && !state.mealsLoading && state.mealsError == null) item { Text("No plan available. Pull to retry or use Retry above.") }
        if (plan?.days?.isEmpty() == true) item { Text("Add dates to this adventure to plan meals.") }
        plan?.days?.forEach { day -> item(key = day.date) {
            ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(dayLabel(day.date), style = MaterialTheme.typography.titleMedium)
                if (day.stays.isNotEmpty()) Text(day.stays.joinToString(" · "), color = MaterialTheme.colorScheme.primary)
                day.departures.forEach { Text("Check out: $it", style = MaterialTheme.typography.bodySmall) }
                day.arrivals.forEach { Text("Check in: $it", style = MaterialTheme.typography.bodySmall) }
                if (day.arrivals.isNotEmpty() && day.departures.isNotEmpty()) Text("Move day", style = MaterialTheme.typography.labelLarge)
                day.slots.forEach { slot -> Column {
                    Text(slot.mealType.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall)
                    if (slot.eatingOut) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Eating Out", Modifier.weight(1f))
                            if (canEdit) TextButton(onClick = { model.mealAction { setMealSlot(trip.id, day.date, slot.mealType, false) } }, enabled = !state.busy) { Text("Clear") }
                        }
                    } else if (slot.meals.isEmpty()) Text("No dishes planned", style = MaterialTheme.typography.bodySmall)
                    slot.meals.forEach { meal -> Column(Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp)) {
                        Text(meal.name)
                        meal.notes?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        if (canEdit) Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick = { onEdit(meal) }) { Text("Edit") }
                            TextButton(onClick = { onMove(meal) }) { Text("Move") }
                            TextButton(onClick = { onCopy(meal) }) { Text("Copy") }
                            TextButton(onClick = { model.mealAction(message = "Saved to library") { saveVariation(trip.id, meal.id) } }, enabled = !state.busy) { Text("Save as meal") }
                            TextButton(onClick = { onRemove(meal) }) { Text("Remove") }
                        }
                    } }
                    if (canEdit) Row {
                        TextButton(onClick = { onPick(MealTarget(day.date, slot.mealType)) }, enabled = !state.busy) { Text("+ Add dish") }
                        if (slot.meals.isEmpty() && !slot.eatingOut) TextButton(onClick = {
                            model.mealAction { setMealSlot(trip.id, day.date, slot.mealType, true) }
                        }, enabled = !state.busy) { Text("Eating Out") }
                    }
                } }
            } }
        } }
        plan?.outsideDates?.takeIf { it.isNotEmpty() }?.let { outside -> item { Text("Outside current dates", style = MaterialTheme.typography.titleMedium) }
            items(outside, key = { it.id }) { meal -> Column {
                Text("${dayLabel(meal.mealDate)} · ${meal.name}")
                if (canEdit) Row {
                    TextButton(onClick = { onMove(meal) }) { Text("Move into trip") }
                    TextButton(onClick = { onRemove(meal) }) { Text("Remove") }
                }
            } } }
    }
}

@Composable
private fun MealPicker(state: AdventuresUiState, model: AdventuresViewModel, target: MealTarget,
    onDismiss: () -> Unit, onCreate: () -> Unit) {
    val trip = state.trip ?: return
    var query by remember(target) { mutableStateOf("") }
    var options by remember(target) { mutableStateOf<List<Meal>>(emptyList()) }
    var optionsQuery by remember(target) { mutableStateOf<String?>(null) }
    var loading by remember(target) { mutableStateOf(true) }
    var error by remember(target) { mutableStateOf<String?>(null) }
    DisposableEffect(model, target) { onDispose { model.invalidatePickerMealSearch() } }
    LaunchedEffect(query, target) {
        loading = true
        error = null
        delay(180)
        val searched = query.trim()
        model.searchPickerMeals(searched) { results, problem ->
            if (results != null) { options = results; optionsQuery = searched }
            error = problem
            loading = false
        }
    }
    val visibleOptions = if (optionsQuery == query.trim()) options else emptyList()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add ${target.type} · ${dayLabel(target.day)}") },
        text = { Column {
            OutlinedTextField(query, { value ->
                if (query != value) {
                    query = value
                    optionsQuery = null
                    loading = true
                    error = null
                    model.invalidatePickerMealSearch()
                }
            }, label = { Text("Search meals") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (loading) Text("Searching…", style = MaterialTheme.typography.bodySmall)
            else if (visibleOptions.isEmpty() && error == null) Text("No matching meals yet.")
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(visibleOptions.sortedWith(compareByDescending<Meal> { it.favorite }.thenByDescending { it.recentlyUsedAt != null }
                    .thenByDescending { it.suggestedType == target.type }.thenByDescending { it.recentlyUsedAt }.thenBy { it.name }), key = { it.id }) { meal ->
                    TextButton(onClick = {
                        if (optionsQuery == query.trim())
                            model.mealAction(onSuccess = onDismiss) { addPlannedMeal(trip.id, meal.id, target.day, target.type) }
                    }, enabled = optionsQuery == query.trim() && !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Text("${if (meal.favorite) "★ " else ""}${meal.name}${if (meal.recentlyUsedAt != null) " · Recent" else ""}")
                    }
                }
            }
        } }, confirmButton = { TextButton(onClick = onCreate) { Text("+ New meal") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun DestinationEditor(choice: Destination, days: List<MealDay>, onDismiss: () -> Unit, onSave: (MealTarget) -> Unit) {
    var day by remember(choice) { mutableStateOf(choice.meal.mealDate) }
    var type by remember(choice) { mutableStateOf(choice.meal.mealType) }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (choice.copy) "Copy ${choice.meal.name}" else "Move ${choice.meal.name}") },
        text = { Column {
            Box { OutlinedButton(onClick = { expanded = true }) { Text(dayLabel(day)) }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) { days.forEach {
                    DropdownMenuItem(text = { Text(dayLabel(it.date)) }, onClick = { day = it.date; expanded = false })
                } }
            }
            Row { mealKinds.forEach { kind -> FilterChip(selected = type == kind, onClick = { type = kind }, label = { Text(kind) }) } }
        } }, confirmButton = { TextButton(onClick = { onSave(MealTarget(day, type)) }) { Text(if (choice.copy) "Copy" else "Move") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun GrocerySection(state: AdventuresUiState, model: AdventuresViewModel, canEdit: Boolean,
    onAdd: () -> Unit, onEdit: (GroceryItem) -> Unit) {
    val trip = state.trip ?: return
    val list = state.groceries
    var hideCompleted by remember(trip.id) { mutableStateOf(false) }
    var inspect by remember(trip.id) { mutableStateOf<GroceryItem?>(null) }
    var remove by remember(trip.id) { mutableStateOf<GroceryItem?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Grocery List", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { model.refreshMeals() }) { Text("Refresh") }
        } }
        if (list != null) {
            item {
                Text("${list.completedCount} of ${list.totalCount} ready")
                LinearProgressIndicator(progress = if (list.totalCount == 0) 0f else list.completedCount.toFloat() / list.totalCount,
                    modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = hideCompleted, onCheckedChange = { hideCompleted = it })
                    Text("Hide completed")
                }
                if (canEdit) Button(onClick = onAdd, enabled = !state.busy) { Text("+ Add grocery or supply") }
            }
            if (list.items.isEmpty()) item { Text("Groceries appear when meals are planned. Add snacks, drinks, or supplies any time.") }
            val visible = list.items.filter { !hideCompleted || !it.completed || it.additionalNeeded }
            visible.groupBy { it.category?.takeIf(String::isNotBlank) ?: "Other" }.forEach { (category, items) ->
                item(key = "category-$category") { Text(category, style = MaterialTheme.typography.titleMedium) }
                items(items, key = { it.id }) { grocery ->
                    ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(6.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = grocery.completed, onCheckedChange = { checked ->
                                model.mealAction { editGrocery(trip.id, grocery.id, patch("completed" to checked)) }
                            }, enabled = canEdit && !state.busy, modifier = Modifier.size(48.dp))
                            Column(Modifier.weight(1f).clickable(enabled = canEdit && !state.busy) {
                                model.mealAction { editGrocery(trip.id, grocery.id, patch("completed" to !grocery.completed)) }
                            }.padding(vertical = 8.dp)) {
                                Text(grocery.name, textDecoration = if (grocery.completed && !grocery.additionalNeeded) TextDecoration.LineThrough else null,
                                    style = MaterialTheme.typography.titleMedium)
                                val totals = if (grocery.manual) amount(grocery.quantity, grocery.unit) else grocery.totals.joinToString("; ") {
                                    listOf(amount(it.quantity, it.unit), it.unspecifiedCount.takeIf { n -> n > 0 }?.let { n -> "$n unspecified" })
                                        .filter { text -> !text.isNullOrBlank() }.joinToString(" + ")
                                }
                                if (totals.isNotBlank()) Text(totals, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (grocery.additionalNeeded) {
                            Text("More needed since this was checked", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                            if (canEdit) TextButton(onClick = { model.mealAction { editGrocery(trip.id, grocery.id, patch("completed" to true)) } },
                                enabled = !state.busy) { Text("Mark current amount ready") }
                        }
                        if (grocery.requirements.isNotEmpty()) TextButton(onClick = { inspect = grocery }) {
                            Text("Needed for ${grocery.requirements.map { it.plannedMealId }.distinct().size} meal(s)")
                        } else if (!grocery.manual) Text("Previously checked; no longer on plan", style = MaterialTheme.typography.bodySmall)
                        if (grocery.manual && canEdit) Row {
                            TextButton(onClick = { onEdit(grocery) }) { Text("Edit") }
                            TextButton(onClick = { remove = grocery }) { Text("Remove") }
                        }
                    } }
                }
            }
        }
    }
    inspect?.let { item -> AlertDialog(onDismissRequest = { inspect = null }, title = { Text(item.name) },
        text = { Column { item.requirements.forEach { requirement ->
            Text("${requirement.mealName}: ${amount(requirement.quantity, requirement.unit).ifBlank { "amount unspecified" }}")
        } } }, confirmButton = { TextButton(onClick = { inspect = null }) { Text("Close") } }) }
    remove?.let { item -> AlertDialog(onDismissRequest = { remove = null }, title = { Text("Remove manual item?") },
        text = { Text(item.name) }, confirmButton = { TextButton(onClick = {
            model.mealAction(onSuccess = { remove = null }) { deleteGrocery(trip.id, item.id) }
        }) { Text("Remove") } }, dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } }) }
}

@Composable
private fun GroceryEditor(existing: GroceryItem?, onDismiss: () -> Unit, onSave: (JsonObject) -> Unit) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: "") }
    var quantity by remember(existing?.id) { mutableStateOf(existing?.quantity ?: "") }
    var unit by remember(existing?.id) { mutableStateOf(existing?.unit ?: "") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "Add grocery or supply" else "Edit manual item") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Item") }, singleLine = true)
            OutlinedTextField(category, { category = it }, label = { Text("Category (e.g. Snacks, Drinks, Camping)") }, singleLine = true)
            OutlinedTextField(quantity, { quantity = it }, label = { Text("Quantity (optional)") }, singleLine = true,
                isError = !validQuantity(quantity))
            OutlinedTextField(unit, { unit = it }, label = { Text("Unit (optional)") }, singleLine = true)
        } }, confirmButton = { TextButton(onClick = { onSave(patch("name" to name.trim(), "category" to category.trim().ifBlank { null },
            "quantity" to quantity.trim().ifBlank { null }, "unit" to unit.trim().ifBlank { null })) },
            enabled = name.trim().isNotEmpty() && name.length <= 200 && category.length <= 100 && unit.length <= 60 && validQuantity(quantity)) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun MealLibrarySection(state: AdventuresUiState, model: AdventuresViewModel, canEdit: Boolean,
    search: String, favoriteOnly: Boolean, type: String?, onSearch: (String) -> Unit,
    onFavoriteFilter: (Boolean) -> Unit, onTypeFilter: (String?) -> Unit,
    onCreate: () -> Unit, onEdit: (Meal) -> Unit, onRemove: (Meal) -> Unit,
    onAddIngredient: () -> Unit, onEditIngredient: (Ingredient) -> Unit, onRemoveIngredient: (Ingredient) -> Unit) {
    val filter = MealLibraryFilter(search.trim(), favoriteOnly, type)
    val meals = state.visibleLibraryMeals(filter)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Meal Library", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (canEdit) Button(onClick = onCreate) { Text("+ Meal") }
        } }
        item {
            OutlinedTextField(search, onSearch, label = { Text("Search meals") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                FilterChip(selected = favoriteOnly, onClick = { onFavoriteFilter(!favoriteOnly) }, label = { Text("Favorites") })
                listOf(null, *mealKinds.toTypedArray()).forEach { kind ->
                    FilterChip(selected = type == kind, onClick = { onTypeFilter(kind) }, label = { Text(kind ?: "All types") })
                }
            }
        }
        if (meals.isEmpty() && !state.mealsLoading && state.mealsError == null && state.mealResultsFilter == filter)
            item { Text("No matching meals yet.") }
        items(meals, key = { it.id }) { meal -> ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${if (meal.favorite) "★ " else ""}${meal.name}", style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull(meal.suggestedType, if (meal.recentlyUsedAt != null) "Recently used" else null).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall)
                Text(meal.ingredients.joinToString(", ") { it.name ?: "Ingredient" }.ifBlank { "No ingredients" })
                meal.notes?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (canEdit) Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = {
                        if (model.hasCurrentLibraryResults(filter))
                            model.mealAction { editMeal(meal.id, patch("favorite" to !meal.favorite)) }
                    }, enabled = !state.busy) {
                        Text(if (meal.favorite) "Unfavorite" else "Favorite")
                    }
                    TextButton(onClick = { if (model.hasCurrentLibraryResults(filter)) onEdit(meal) }) { Text("Edit") }
                    TextButton(onClick = { if (model.hasCurrentLibraryResults(filter)) onRemove(meal) }) { Text("Remove") }
                }
            }
        } }
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Ingredients", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (canEdit) TextButton(onClick = onAddIngredient) { Text("+ Ingredient") }
        } }
        items(state.ingredients, key = { "ingredient-${it.id}" }) { ingredient -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(ingredient.name); ingredient.category?.let { Text(it, style = MaterialTheme.typography.bodySmall) } }
            if (canEdit) {
                TextButton(onClick = { onEditIngredient(ingredient) }) { Text("Edit") }
                TextButton(onClick = { onRemoveIngredient(ingredient) }) { Text("Remove") }
            }
        } }
    }
}

@Composable
private fun IngredientEditor(existing: Ingredient?, onDismiss: () -> Unit, onSave: (JsonObject) -> Unit) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: "") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "New ingredient" else "Edit ingredient") },
        text = { Column {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
            OutlinedTextField(category, { category = it }, label = { Text("Grocery category (optional)") }, singleLine = true)
        } }, confirmButton = { TextButton(onClick = { onSave(patch("name" to name.trim(), "category" to category.trim().ifBlank { null })) },
            enabled = name.trim().isNotEmpty() && name.length <= 200 && category.length <= 100) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun MealEditor(existing: Meal?, suggestedType: String?, model: AdventuresViewModel,
    onDismiss: () -> Unit, onSave: (JsonObject) -> Unit) {
    var name by remember(existing?.id, suggestedType) { mutableStateOf(existing?.name ?: "") }
    var notes by remember(existing?.id, suggestedType) { mutableStateOf(existing?.notes ?: "") }
    var favorite by remember(existing?.id, suggestedType) { mutableStateOf(existing?.favorite ?: false) }
    var type by remember(existing?.id, suggestedType) { mutableStateOf(existing?.suggestedType ?: suggestedType) }
    var rows by remember(existing?.id, suggestedType) { mutableStateOf(existing?.ingredients.orEmpty().map {
        IngredientRow(it.ingredientId, it.name ?: "Ingredient", it.category, it.quantity ?: "", it.unit ?: "")
    }) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "New meal" else "Edit meal") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Meal name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(null, *mealKinds.toTypedArray()).forEach { kind ->
                    FilterChip(selected = type == kind, onClick = { type = kind }, label = { Text(kind ?: "Any time") })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(favorite, { favorite = it }); Text("Favorite") }
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
            IngredientRows(rows, model) { rows = it }
        } }, confirmButton = { TextButton(onClick = { onSave(patch("name" to name.trim(), "suggested_type" to type,
            "favorite" to favorite, "notes" to notes.trim().ifBlank { null }, "ingredients" to ingredientSpecs(rows))) },
            enabled = name.trim().isNotEmpty() && name.length <= 200 && rows.size <= 100 && rows.all { validQuantity(it.quantity) && it.unit.length <= 60 }) {
            Text("Save")
        } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun PlannedEditor(planned: PlannedMeal, model: AdventuresViewModel,
    onDismiss: () -> Unit, onSave: (JsonObject) -> Unit) {
    var name by remember(planned.id) { mutableStateOf(planned.name) }
    var notes by remember(planned.id) { mutableStateOf(planned.notes ?: "") }
    var rows by remember(planned.id) { mutableStateOf(planned.ingredients.map {
        IngredientRow(it.ingredientId, it.name ?: "Ingredient", it.category, it.quantity ?: "", it.unit ?: "")
    }) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Edit this trip’s dish") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("The reusable meal will not change.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(name, { name = it }, label = { Text("Dish name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
            IngredientRows(rows, model) { rows = it }
        } }, confirmButton = { TextButton(onClick = { onSave(patch("name" to name.trim(), "notes" to notes.trim().ifBlank { null },
            "ingredients" to ingredientSpecs(rows))) }, enabled = name.trim().isNotEmpty() && name.length <= 200 && rows.size <= 100 &&
            rows.all { validQuantity(it.quantity) && it.unit.length <= 60 }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun IngredientRows(rows: List<IngredientRow>, model: AdventuresViewModel, onChange: (List<IngredientRow>) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    var replacing by remember { mutableIntStateOf(-1) }
    Text("Ingredients", style = MaterialTheme.typography.titleMedium)
    rows.forEachIndexed { index, row -> Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.name, Modifier.weight(1f))
            TextButton(onClick = { replacing = index; picking = true }) { Text("Change") }
            TextButton(onClick = { onChange(rows.filterIndexed { i, _ -> i != index }) }) { Text("Remove") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(row.quantity, { value -> onChange(rows.toMutableList().apply { set(index, row.copy(quantity = value)) }) },
                label = { Text("Quantity") }, isError = !validQuantity(row.quantity), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(row.unit, { value -> onChange(rows.toMutableList().apply { set(index, row.copy(unit = value)) }) },
                label = { Text("Unit") }, singleLine = true, modifier = Modifier.weight(1f))
        }
    } }
    TextButton(onClick = { replacing = -1; picking = true }) { Text("+ Add ingredient") }
    if (picking) IngredientPicker(model, selectedIds = rows.map { it.id }.filterIndexed { index, _ -> index != replacing },
        onDismiss = { picking = false }) { ingredient ->
        val next = IngredientRow(ingredient.id, ingredient.name, ingredient.category)
        onChange(if (replacing >= 0 && replacing < rows.size) rows.toMutableList().apply { set(replacing, next) } else rows + next)
        picking = false
    }
}

@Composable
private fun IngredientPicker(model: AdventuresViewModel, selectedIds: List<String>, onDismiss: () -> Unit,
    onSelect: (Ingredient) -> Unit) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var options by remember { mutableStateOf<List<Ingredient>>(emptyList()) }
    var optionsQuery by remember { mutableStateOf<String?>(null) }
    DisposableEffect(model) { onDispose { model.invalidateIngredientSearch() } }
    LaunchedEffect(query) {
        delay(180)
        val searched = query.trim()
        model.searchIngredients(searched) { options = it; optionsQuery = searched }
    }
    val visibleOptions = if (optionsQuery == query.trim()) options else emptyList()
    val exact = visibleOptions.any { it.name.equals(query.trim(), ignoreCase = true) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Choose ingredient") }, text = { Column {
        OutlinedTextField(query, { value ->
            if (query != value) {
                query = value
                optionsQuery = null
                model.invalidateIngredientSearch()
            }
        },
            label = { Text("Search ingredients") }, singleLine = true)
        LazyColumn(Modifier.heightIn(max = 260.dp)) {
            items(visibleOptions.filter { it.id !in selectedIds }, key = { it.id }) { ingredient ->
                TextButton(onClick = { onSelect(ingredient) }, modifier = Modifier.fillMaxWidth()) {
                    Text("${ingredient.name}${ingredient.category?.let { " · $it" } ?: ""}")
                }
            }
        }
        if (query.trim().isNotEmpty() && !exact) {
            OutlinedTextField(category, { category = it }, label = { Text("New ingredient category") }, singleLine = true)
            TextButton(onClick = {
                var created: Ingredient? = null
                model.mealAction(onSuccess = { created?.let(onSelect) }) {
                    created = createIngredient(patch("name" to query.trim(), "category" to category.trim().ifBlank { null }))
                }
            }, enabled = query.length <= 200 && category.length <= 100) { Text("+ Create ${query.trim()}") }
        }
    } }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}
