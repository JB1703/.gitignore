package com.example.unitconverterapp


import android.os.Bundle
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.addTextChangedListener
import com.example.unitconverterapp.databinding.ActivityMainBinding
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode


data class ConversionUnit(

    val name: String,
    var toBase: (BigDecimal) -> BigDecimal,
    var fromBase: (BigDecimal) -> BigDecimal
) {
    override fun toString(): String = name
}

data class ConversionCategory(
    val name: String,
    val units: List<ConversionUnit>
) {
    override fun toString(): String = name
}

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var conversionCategories: List<ConversionCategory>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        conversionCategories = parseConversionDataFromXml()

        setupUI()
    }

    private fun setupUI() {
        val categoryAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, conversionCategories)
        categoryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.categorySpinner.adapter = categoryAdapter

        binding.categorySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                updateUnitSpinners(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val conversionListener = { convert() }
        binding.fromUnitSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) = conversionListener()
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        binding.toUnitSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) = conversionListener()
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        binding.inputValue.addTextChangedListener { conversionListener() }

        binding.swapButton.setOnClickListener { swapUnits() }
        binding.inputValue.setText("1")
    }

    private fun updateUnitSpinners(categoryIndex: Int) {
        val selectedCategory = conversionCategories[categoryIndex]
        val unitAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, selectedCategory.units)
        unitAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)

        binding.fromUnitSpinner.adapter = unitAdapter
        binding.toUnitSpinner.adapter = unitAdapter

        // Set default selection if needed
        binding.fromUnitSpinner.setSelection(0)
        binding.toUnitSpinner.setSelection(1.coerceAtMost(selectedCategory.units.size - 1))
    }
    private fun parseConversionDataFromXml(): List<ConversionCategory> {
        val categories = mutableListOf<ConversionCategory>()
        val parser = resources.getXml(R.xml.conversion_data)
        var eventType = parser.eventType

        var currentCategoryUnits = mutableListOf<ConversionUnit>()
        var categoryName = ""

        try {
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "category" -> {
                                categoryName = parser.getAttributeValue(null, "name")
                                currentCategoryUnits = mutableListOf()
                            }
                            "unit" -> {
                                val unitName = parser.getAttributeValue(null, "name")
                                val toBaseFactor = parser.getAttributeValue(null, "to_base")
                                val fromBaseFactor = parser.getAttributeValue(null, "from_base")

                                val unit = createConversionUnit(unitName, toBaseFactor, fromBaseFactor)
                                currentCategoryUnits.add(unit)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "category" && categoryName.isNotEmpty()) {
                            categories.add(ConversionCategory(categoryName, currentCategoryUnits))
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (e: XmlPullParserException) {
            e.printStackTrace()
            Toast.makeText(this, "Error parsing XML data", Toast.LENGTH_LONG).show()
        } catch (e: IOException) {
            e.printStackTrace()
            Toast.makeText(this, "Could not read XML data", Toast.LENGTH_LONG).show()
        }

        return categories
    }
    private fun createConversionUnit(name: String, toBaseFactor: String?, fromBaseFactor: String?): ConversionUnit {
        if (name == "Celsius" || name == "Fahrenheit" || name == "Kelvin") {
            return when (name) {
                "Celsius" -> ConversionUnit("Celsius",
                    toBase = { it }, // Base unit is Celsius
                    fromBase = { it }
                )
                "Fahrenheit" -> ConversionUnit("Fahrenheit",
                    toBase = { (it - BigDecimal(32)) * BigDecimal(5) / BigDecimal(9) }, // to Celsius
                    fromBase = { (it * BigDecimal(9) / BigDecimal(5)) + BigDecimal(32) } // from Celsius
                )
                else -> // Kelvin
                    ConversionUnit("Kelvin",
                        toBase = { it - BigDecimal("273.15") }, // to Celsius
                        fromBase = { it + BigDecimal("273.15") } // from Celsius
                    )
            }
        }
        val toBaseBD = toBaseFactor?.let { BigDecimal(it) } ?: BigDecimal.ONE
        val fromBaseBD = fromBaseFactor?.let { BigDecimal(it) } ?: BigDecimal.ONE

        return ConversionUnit(
            name = name,
            toBase = { it * toBaseBD },
            fromBase = { it * fromBaseBD }
        )
    }
    private fun convert() {
        val fromUnit = binding.fromUnitSpinner.selectedItem as? ConversionUnit ?: return
        val toUnit = binding.toUnitSpinner.selectedItem as? ConversionUnit ?: return

        val inputValueStr = binding.inputValue.text.toString()
        if (inputValueStr.isEmpty() || inputValueStr == "." || inputValueStr == "-") return

        try {
            val inputValue = BigDecimal(inputValueStr)
            val baseValue = fromUnit.toBase(inputValue)
            val resultValue = toUnit.fromBase(baseValue)
            val scaledResult = resultValue.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
            binding.resultText.text = "${scaledResult.toPlainString()} ${toUnit.name}"

        } catch (e: NumberFormatException) {
            binding.resultText.text = "Invalid Number"
        }
    }

    private fun swapUnits() {
        val fromIndex = binding.fromUnitSpinner.selectedItemPosition
        val toIndex = binding.toUnitSpinner.selectedItemPosition

        binding.fromUnitSpinner.setSelection(toIndex)
        binding.toUnitSpinner.setSelection(fromIndex)
    }
}
