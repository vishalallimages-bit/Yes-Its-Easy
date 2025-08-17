package com.example.kitchenexpert.fragments

import android.R
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.common.data.dao.FoodMenuDao
import com.example.common.data.entities.FoodCategory
import com.example.common.data.entities.FoodItem
import com.example.common.data.entities.Ingredient
import com.example.kitchenexpert.databinding.DialogAddCategoryBinding
import com.example.kitchenexpert.databinding.DialogAddFoodItemBinding
import com.example.kitchenexpert.databinding.DialogFoodMenuBinding
import com.example.kitchenexpert.adapters.FoodMenuAdapter
import com.example.kitchenexpert.viewmodel.MainViewModel
import com.google.android.material.snackbar.Snackbar
import com.itextpdf.text.Document
import com.itextpdf.text.FontFactory
import com.itextpdf.text.Paragraph
import com.itextpdf.text.pdf.PdfPCell
import com.itextpdf.text.pdf.PdfPTable
import com.itextpdf.text.pdf.PdfWriter
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class FoodMenuFragment : Fragment() {

    private var _binding: DialogFoodMenuBinding? = null
    private val binding get() = _binding!!

    private val organizationId: Long by lazy {
        getOrganizationId(requireContext())
    }

    private val hotelId: Long by lazy {
        requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            .getLong("currentHotelId", -1L)
    }

    private val mainViewModel: MainViewModel by viewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(
                    AppCommonDatabase.Companion.getDatabase(requireContext()),
                    organizationId,
                    hotelId // ✅ Added
                ) as T
            }
        }
    }


    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogFoodMenuBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupFab()
        setupShareButton()
        (activity as? AppCompatActivity)?.supportActionBar?.title = "Food Menu"
    }

    private fun setupRecyclerView() {
        binding.foodMenuRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        val adapter = FoodMenuAdapter(
            onQuantityChanged = { _, _ -> },
            onCategoryClick = { category -> showEditCategoryDialog(category) },
            onFoodItemClick = { foodItem -> showEditFoodItemDialog(foodItem) },
            onManualQuantityInput = null,
            onTotalAmountChanged = null,
            showQuantityPicker = false
        )
        binding.foodMenuRecyclerView.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            mainViewModel.categorizedFoodItems.collect { categorizedItems ->
                val flatList: List<Any> = categorizedItems.flatMap { categoryItem ->
                    val items = categoryItem.items ?: emptyList()
                    listOf(categoryItem as Any) + items.map { it as Any }
                }
                adapter.submitList(flatList)
                if (categorizedItems.isEmpty() || categorizedItems.all { it.items.isNullOrEmpty() }) {
                    Snackbar.make(binding.root, "No food items available", Snackbar.LENGTH_SHORT).show()
                } else {
                    Snackbar.make(
                        binding.root,
                        "Loaded ${categorizedItems.sumOf { it.items?.size?.toLong() ?: 0L }} food items",
                        Snackbar.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun setupFab() {
        binding.fabAddMenuItem.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Add New")
                .setItems(arrayOf("Add Category", "Add Food Item")) { _, which ->
                    when (which) {
                        0 -> showAddFoodCategoryDialog()
                        1 -> showAddFoodItemDialog()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun setupShareButton() {
        binding.btnShareMenu.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                mainViewModel.categorizedFoodItems.collect { categorizedItems ->
                    if (categorizedItems.isEmpty()) {
                        Snackbar.make(binding.root, "No menu items to share", Snackbar.LENGTH_SHORT).show()
                    } else {
                        AlertDialog.Builder(requireContext())
                            .setTitle("Share Menu")
                            .setItems(arrayOf("Share as Text (WhatsApp)", "Share as PDF")) { _, which ->
                                when (which) {
                                    0 -> shareAsText(categorizedItems)
                                    1 -> shareAsPdf(categorizedItems)
                                }
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                }
            }
        }
    }

    private fun shareAsText(categorizedItems: List<FoodMenuDao.CategorizedFoodItems>) {
        val shareText = buildShareText(categorizedItems)
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
            setPackage("com.whatsapp")
        }
        try {
            startActivity(Intent.createChooser(shareIntent, "Share Menu via WhatsApp"))
        } catch (e: Exception) {
            Snackbar.make(binding.root, "WhatsApp not installed", Snackbar.LENGTH_SHORT).show()
        }
    }


    private fun shareAsPdf(categorizedItems: List<FoodMenuDao.CategorizedFoodItems>) {
        try {
            val pdfFile =
                File(requireContext().cacheDir, "FoodMenu_${System.currentTimeMillis()}.pdf")
            val document = Document()
            PdfWriter.getInstance(document, FileOutputStream(pdfFile))
            document.open()
            document.add(
                Paragraph(
                    "Food Menu",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18f)
                )
            )

            categorizedItems.forEach { categoryItem ->
                document.add(
                    Paragraph(
                        categoryItem.name,
                        FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14f)
                    )
                )
                val table = PdfPTable(3)
                table.widthPercentage = 100f
                val bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11f)
                val regular = FontFactory.getFont(FontFactory.HELVETICA, 11f)

                table.addCell(PdfPCell(Paragraph("Item", bold)))
                table.addCell(PdfPCell(Paragraph("Cost", bold)))
                table.addCell(PdfPCell(Paragraph("Final Price", bold)))

                categoryItem.items?.forEach { item ->
                    table.addCell(PdfPCell(Paragraph(item.name, regular)))
                    table.addCell(
                        PdfPCell(
                            Paragraph(
                                String.Companion.format(
                                    Locale.US,
                                    "₹%.2f",
                                    item.cost
                                ), regular
                            )
                        )
                    )
                    table.addCell(
                        PdfPCell(
                            Paragraph(
                                String.Companion.format(
                                    Locale.US,
                                    "₹%.2f",
                                    item.cost * (1.0 + item.gst / 100.0)
                                ), regular
                            )
                        )
                    )
                }
                document.add(table)
                document.add(Paragraph(" "))
            }
            document.close()

            val uri = FileProvider.getUriForFile(requireContext(), "${requireContext().packageName}.provider", pdfFile)
            val shareIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_STREAM, uri)
                type = "application/pdf"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            startActivity(Intent.createChooser(shareIntent, "Share Menu as PDF"))
            pdfFile.deleteOnExit()
        } catch (e: Exception) {
            Snackbar.make(binding.root, "Error creating PDF: ${e.message}", Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun buildShareText(categorizedItems: List<FoodMenuDao.CategorizedFoodItems>): String {
        return categorizedItems.joinToString("\n\n") { categoryItem ->
            val header = categoryItem.name
            val items = categoryItem.items?.joinToString("\n") { item ->
                String.Companion.format(Locale.US, "%-15s ₹%-8.2f ₹%-8.2f", item.name, item.cost, item.cost * (1.0 + item.gst / 100.0))
            } ?: ""
            "$header\nItem            Cost     Final Price\n$items"
        }
    }

    // ---- DIALOGS: Add/Edit Category, Add/Edit Food Item ----

    private fun showAddFoodCategoryDialog() {
        val dialogBinding = DialogAddCategoryBinding.inflate(layoutInflater)
        AlertDialog.Builder(requireContext())
            .setTitle("Add New Food Category")
            .setView(dialogBinding.root)
            .setPositiveButton("Add") { _, _ ->
                val categoryName = dialogBinding.editCategoryName.text.toString().trim()
                if (categoryName.isNotEmpty()) {
                    val category = FoodCategory(
                        name = categoryName,
                        organizationId = organizationId,
                        hotelId = hotelId
                    )
                    viewLifecycleOwner.lifecycleScope.launch {
                        when (val result = mainViewModel.insertFoodCategory(category)) {
                            is DataRepository.Result.Success -> Snackbar.make(binding.root, "Category added: $categoryName", Snackbar.LENGTH_SHORT).show()
                            is DataRepository.Result.Error -> Snackbar.make(binding.root, "Error adding category: ${result.exception.message}", Snackbar.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Snackbar.make(binding.root, "Category name required", Snackbar.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
            .show()
    }

    private fun showEditCategoryDialog(category: FoodMenuDao.CategorizedFoodItems) {
        val dialogBinding = DialogAddCategoryBinding.inflate(layoutInflater)
        dialogBinding.editCategoryName.setText(category.name)

        AlertDialog.Builder(requireContext())
            .setTitle("Edit Food Category")
            .setView(dialogBinding.root)
            .setPositiveButton("Update") { _, _ ->
                val newName = dialogBinding.editCategoryName.text.toString().trim()
                if (newName.isNotEmpty()) {
                    val updatedCategory = FoodCategory(
                        id = category.id,
                        name = newName,
                        organizationId = organizationId,
                        hotelId = hotelId
                    )
                    viewLifecycleOwner.lifecycleScope.launch {
                        when (val result = mainViewModel.updateFoodCategory(updatedCategory)) {
                            is DataRepository.Result.Success -> Snackbar.make(binding.root, "Category updated: $newName", Snackbar.LENGTH_SHORT).show()
                            is DataRepository.Result.Error -> Snackbar.make(binding.root, "Error updating category: ${result.exception.message}", Snackbar.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Snackbar.make(binding.root, "Category name required", Snackbar.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Delete") { _, _ ->
                AlertDialog.Builder(requireContext())
                    .setTitle("Confirm Delete")
                    .setMessage("Are you sure you want to delete the category '${category.name}'? This will also delete all associated food items.")
                    .setPositiveButton("Confirm") { _, _ ->
                        viewLifecycleOwner.lifecycleScope.launch {
                            when (val result = mainViewModel.deleteFoodCategory(
                                FoodCategory(
                                    id = category.id,
                                    name = category.name,
                                    organizationId = organizationId,
                                    hotelId = hotelId
                                )
                            )) {
                                is DataRepository.Result.Success -> Snackbar.make(binding.root, "Category deleted: ${category.name}", Snackbar.LENGTH_SHORT).show()
                                is DataRepository.Result.Error -> Snackbar.make(binding.root, "Error deleting category: ${result.exception.message}", Snackbar.LENGTH_SHORT).show()
                            }
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .create()
            .show()
    }

    private fun showAddFoodItemDialog() {
        val dialogBinding = DialogAddFoodItemBinding.inflate(layoutInflater)
        val categories = mutableListOf<FoodCategory>()
        val categoryAdapter =
            ArrayAdapter(requireContext(), R.layout.simple_spinner_item, mutableListOf<String>())
        categoryAdapter.setDropDownViewResource(R.layout.simple_spinner_dropdown_item)
        dialogBinding.spinnerCategory.adapter = categoryAdapter

        viewLifecycleOwner.lifecycleScope.launch {
            mainViewModel.categorizedFoodItems.collect { cats ->
                categories.clear()
                categories.addAll(cats.map {
                    FoodCategory(
                        id = it.id,
                        name = it.name,
                        organizationId = organizationId,
                        hotelId = hotelId
                    )
                })
                categoryAdapter.clear()
                categoryAdapter.addAll(cats.map { it.name })
                categoryAdapter.notifyDataSetChanged()
                if (cats.isNotEmpty()) {
                    dialogBinding.spinnerCategory.setSelection(0)
                } else {
                    Snackbar.make(binding.root, "No categories available. Add a category first.", Snackbar.LENGTH_SHORT).show()
                }
            }
        }

        val ingredientViews = mutableListOf<View>()
        fun addIngredientRow(ingredient: Ingredient? = null) {
            val ingredientView = layoutInflater.inflate(com.example.kitchenexpert.R.layout.item_ingredient, dialogBinding.ingredientsContainer, false)
            val spinnerUnit = ingredientView.findViewById<Spinner>(com.example.kitchenexpert.R.id.spinner_unit)
            val editName = ingredientView.findViewById<EditText>(com.example.kitchenexpert.R.id.edit_ingredient_name)
            val editQuantity = ingredientView.findViewById<EditText>(com.example.kitchenexpert.R.id.edit_quantity)
            ArrayAdapter.createFromResource(
                requireContext(),
                com.example.kitchenexpert.R.array.unit_options,
                R.layout.simple_spinner_item
            ).also { adapter ->
                adapter.setDropDownViewResource(R.layout.simple_spinner_dropdown_item)
                spinnerUnit.adapter = adapter
                if (ingredient != null) {
                    editName.setText(ingredient.name)
                    editQuantity.setText(ingredient.quantity.toString())
                    val unitIndex = adapter.getPosition(ingredient.unit)
                    if (unitIndex >= 0) spinnerUnit.setSelection(unitIndex)
                }
            }
            dialogBinding.ingredientsContainer.addView(ingredientView)
            ingredientViews.add(ingredientView)
        }
        addIngredientRow()

        dialogBinding.btnAddIngredient.setOnClickListener {
            addIngredientRow()
        }

        dialogBinding.editHsnCode.visibility = View.VISIBLE

        AlertDialog.Builder(requireContext())
            .setTitle("Add New Food Item")
            .setView(dialogBinding.root)
            .setPositiveButton("Add") { _, _ ->
                val dishName = dialogBinding.editDishName.text.toString().trim()
                val categoryIndex = dialogBinding.spinnerCategory.selectedItemPosition
                val cost = dialogBinding.editCost.text.toString().toDoubleOrNull() ?: 0.0
                val gst = dialogBinding.editGst.text.toString().toDoubleOrNull() ?: 0.0
                val hsnCode = dialogBinding.editHsnCode.text.toString().trim()

                if (dishName.isNotEmpty() && categoryIndex >= 0 && categories.isNotEmpty() && hsnCode.isNotEmpty()) {
                    val category = categories[categoryIndex]
                    val foodItem = FoodItem(
                        name = dishName,
                        categoryId = category.id,
                        cost = cost,
                        gst = gst,
                        hsnCode = hsnCode,
                        organizationId = organizationId,
                        hotelId = hotelId
                    )
                    val ingredients = ingredientViews.mapNotNull { view ->
                        val editIngredientName = view.findViewById<EditText>(com.example.kitchenexpert.R.id.edit_ingredient_name)
                        val spinnerUnit = view.findViewById<Spinner>(com.example.kitchenexpert.R.id.spinner_unit)
                        val editQuantity = view.findViewById<EditText>(com.example.kitchenexpert.R.id.edit_quantity)
                        val name = editIngredientName.text.toString().trim()
                        val unit = spinnerUnit.selectedItem?.toString() ?: ""
                        val quantity = editQuantity.text.toString().toDoubleOrNull() ?: 0.0
                        if (name.isNotEmpty() && unit.isNotEmpty()) {
                            Ingredient(
                                name = name,
                                unit = unit,
                                quantity = quantity,
                                foodItemId = 0,
                                organizationId = organizationId,
                                hotelId = hotelId
                            )
                        } else null
                    }
                    viewLifecycleOwner.lifecycleScope.launch {
                        when (val result = mainViewModel.insertFoodItem(foodItem)) {
                            is DataRepository.Result.Success -> {
                                val foodItemId = result.data
                                ingredients.forEach { ingredient ->
                                    mainViewModel.insertIngredient(ingredient.copy(foodItemId = foodItemId, organizationId = organizationId))
                                }
                                Snackbar.make(binding.root, "Food item added: $dishName", Snackbar.LENGTH_SHORT).show()
                            }
                            is DataRepository.Result.Error -> {
                                Snackbar.make(binding.root, "Error adding food item: ${result.exception.message}", Snackbar.LENGTH_SHORT).show()
                            }
                        }
                    }
                } else {
                    Snackbar.make(binding.root, "Dish name, category, and HSN code required", Snackbar.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
            .show()
    }

    private fun showEditFoodItemDialog(foodItem: FoodItem) {
        val dialogBinding = DialogAddFoodItemBinding.inflate(layoutInflater)
        dialogBinding.editDishName.setText(foodItem.name)
        dialogBinding.editCost.setText(foodItem.cost.toString())
        dialogBinding.editGst.setText(foodItem.gst.toString())
        dialogBinding.editHsnCode.setText(foodItem.hsnCode)
        dialogBinding.editHsnCode.visibility = View.VISIBLE

        val categories = mutableListOf<FoodCategory>()
        val categoryAdapter =
            ArrayAdapter(requireContext(), R.layout.simple_spinner_item, mutableListOf<String>())
        categoryAdapter.setDropDownViewResource(R.layout.simple_spinner_dropdown_item)
        dialogBinding.spinnerCategory.adapter = categoryAdapter

        viewLifecycleOwner.lifecycleScope.launch {
            mainViewModel.categorizedFoodItems.collect { cats ->
                categories.clear()
                categories.addAll(cats.map {
                    FoodCategory(
                        id = it.id,
                        name = it.name,
                        organizationId = organizationId,
                        hotelId = hotelId
                    )
                })
                categoryAdapter.clear()
                categoryAdapter.addAll(cats.map { it.name })
                categoryAdapter.notifyDataSetChanged()
                val selectedCategoryIndex = categories.indexOfFirst { it.id == foodItem.categoryId }
                if (selectedCategoryIndex >= 0) {
                    dialogBinding.spinnerCategory.setSelection(selectedCategoryIndex)
                } else if (cats.isNotEmpty()) {
                    dialogBinding.spinnerCategory.setSelection(0)
                }
            }
        }

        val ingredientViews = mutableListOf<View>()
        fun addIngredientRow(ingredient: Ingredient? = null) {
            val ingredientView = layoutInflater.inflate(com.example.kitchenexpert.R.layout.item_ingredient, dialogBinding.ingredientsContainer, false)
            val spinnerUnit = ingredientView.findViewById<Spinner>(com.example.kitchenexpert.R.id.spinner_unit)
            val editName = ingredientView.findViewById<EditText>(com.example.kitchenexpert.R.id.edit_ingredient_name)
            val editQuantity = ingredientView.findViewById<EditText>(com.example.kitchenexpert.R.id.edit_quantity)
            ArrayAdapter.createFromResource(
                requireContext(),
                com.example.kitchenexpert.R.array.unit_options,
                R.layout.simple_spinner_item
            ).also { adapter ->
                adapter.setDropDownViewResource(R.layout.simple_spinner_dropdown_item)
                spinnerUnit.adapter = adapter
                if (ingredient != null) {
                    editName.setText(ingredient.name)
                    editQuantity.setText(ingredient.quantity.toString())
                    val unitIndex = adapter.getPosition(ingredient.unit)
                    if (unitIndex >= 0) spinnerUnit.setSelection(unitIndex)
                }
            }
            dialogBinding.ingredientsContainer.addView(ingredientView)
            ingredientViews.add(ingredientView)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            AppCommonDatabase.Companion.getDatabase(requireContext()).foodMenuDao()
                .getIngredientsForFoodItem(foodItem.id, organizationId, hotelId = hotelId)
                .collect { ingredients ->
                    dialogBinding.ingredientsContainer.removeAllViews()
                    ingredientViews.clear()
                    if (ingredients.isEmpty()) {
                        addIngredientRow()
                    } else {
                        ingredients.forEach { addIngredientRow(it) }
                    }
                }
        }

        dialogBinding.btnAddIngredient.setOnClickListener {
            addIngredientRow()
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Edit Food Item")
            .setView(dialogBinding.root)
            .setPositiveButton("Update") { _, _ ->
                val dishName = dialogBinding.editDishName.text.toString().trim()
                val categoryIndex = dialogBinding.spinnerCategory.selectedItemPosition
                val cost = dialogBinding.editCost.text.toString().toDoubleOrNull() ?: 0.0
                val gst = dialogBinding.editGst.text.toString().toDoubleOrNull() ?: 0.0
                val hsnCode = dialogBinding.editHsnCode.text.toString().trim()

                if (dishName.isNotEmpty() && categoryIndex >= 0 && categories.isNotEmpty() && hsnCode.isNotEmpty()) {
                    val category = categories[categoryIndex]
                    val updatedFoodItem = foodItem.copy(
                        name = dishName,
                        categoryId = category.id,
                        cost = cost,
                        gst = gst,
                        hsnCode = hsnCode,
                        organizationId = organizationId
                    )
                    val newIngredients = ingredientViews.mapNotNull { view ->
                        val editIngredientName = view.findViewById<EditText>(com.example.kitchenexpert.R.id.edit_ingredient_name)
                        val spinnerUnit = view.findViewById<Spinner>(com.example.kitchenexpert.R.id.spinner_unit)
                        val editQuantity = view.findViewById<EditText>(com.example.kitchenexpert.R.id.edit_quantity)
                        val name = editIngredientName.text.toString().trim()
                        val unit = spinnerUnit.selectedItem?.toString() ?: ""
                        val quantity = editQuantity.text.toString().toDoubleOrNull() ?: 0.0
                        if (name.isNotEmpty() && unit.isNotEmpty()) {
                            Ingredient(
                                name = name,
                                unit = unit,
                                quantity = quantity,
                                foodItemId = foodItem.id,
                                organizationId = organizationId,
                                hotelId = hotelId
                            )
                        } else null
                    }
                    viewLifecycleOwner.lifecycleScope.launch {
                        when (val result = mainViewModel.updateFoodItem(updatedFoodItem)) {
                            is DataRepository.Result.Success -> {
                                when (val deleteResult = mainViewModel.deleteIngredientsForFoodItem(foodItem.id)) {
                                    is DataRepository.Result.Success -> {
                                        newIngredients.forEach { ingredient ->
                                            mainViewModel.insertIngredient(ingredient)
                                        }
                                        Snackbar.make(binding.root, "Food item updated: $dishName", Snackbar.LENGTH_SHORT).show()
                                    }
                                    is DataRepository.Result.Error -> {
                                        Snackbar.make(binding.root, "Error updating ingredients: ${deleteResult.exception.message}", Snackbar.LENGTH_SHORT).show()
                                    }
                                }
                            }
                            is DataRepository.Result.Error -> {
                                Snackbar.make(binding.root, "Error updating food item: ${result.exception.message}", Snackbar.LENGTH_SHORT).show()
                            }
                        }
                    }
                } else {
                    Snackbar.make(binding.root, "Dish name, category, and HSN code required", Snackbar.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Delete") { _, _ ->
                AlertDialog.Builder(requireContext())
                    .setTitle("Confirm Delete")
                    .setMessage("Are you sure you want to delete the food item '${foodItem.name}'?")
                    .setPositiveButton("Confirm") { _, _ ->
                        viewLifecycleOwner.lifecycleScope.launch {
                            when (val result = mainViewModel.deleteFoodItem(foodItem)) {
                                is DataRepository.Result.Success -> {
                                    Snackbar.make(binding.root, "Food item deleted: ${foodItem.name}", Snackbar.LENGTH_SHORT).show()
                                }
                                is DataRepository.Result.Error -> {
                                    Snackbar.make(binding.root, "Error deleting food item: ${result.exception.message}", Snackbar.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .create()
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // Utility: Get organizationId from SharedPreferences
    fun getOrganizationId(context: Context): Long {
        return context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            .getLong("organizationId", 0L)
    }

}