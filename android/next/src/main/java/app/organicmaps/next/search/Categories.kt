package app.organicmaps.next.search

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.Museum
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.ui.graphics.vector.ImageVector
import app.organicmaps.next.R

data class Category(@StringRes val label: Int, @StringRes val query: Int, val icon: ImageVector)

val Categories =
    listOf(
        Category(R.string.cat_eat, R.string.cat_eat_query, Icons.Outlined.Restaurant),
        Category(R.string.cat_hotel, R.string.cat_hotel_query, Icons.Outlined.Hotel),
        Category(R.string.cat_sights, R.string.cat_sights_query, Icons.Outlined.Museum),
        Category(R.string.cat_fuel, R.string.cat_fuel_query, Icons.Outlined.LocalGasStation),
        Category(R.string.cat_parking, R.string.cat_parking_query, Icons.Outlined.LocalParking),
        Category(R.string.cat_groceries, R.string.cat_groceries_query, Icons.Outlined.ShoppingCart),
        Category(R.string.cat_shopping, R.string.cat_shopping_query, Icons.Outlined.ShoppingBag),
        Category(R.string.cat_pharmacy, R.string.cat_pharmacy_query, Icons.Outlined.LocalPharmacy),
    )
