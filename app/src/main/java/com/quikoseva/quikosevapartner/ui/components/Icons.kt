package com.quikoseva.quikosevapartner.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Agriculture
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CarRepair
import androidx.compose.material.icons.rounded.Carpenter
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Festival
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.HomeRepairService
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.MiscellaneousServices
import androidx.compose.material.icons.rounded.Plumbing
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.ui.graphics.vector.ImageVector

/** Maps category icon keys to the same rounded icons the customer app uses. */
fun categoryIcon(key: String): ImageVector = when (key) {
    "electrical" -> Icons.Rounded.ElectricalServices
    "plumbing" -> Icons.Rounded.Plumbing
    "decoration" -> Icons.Rounded.Celebration
    "tent" -> Icons.Rounded.Festival
    "dj" -> Icons.Rounded.Speaker
    "photography" -> Icons.Rounded.CameraAlt
    "catering" -> Icons.Rounded.RestaurantMenu
    "carpenter" -> Icons.Rounded.Carpenter
    "painting" -> Icons.Rounded.FormatPaint
    "construction" -> Icons.Rounded.Engineering
    "cleaning" -> Icons.Rounded.CleaningServices
    "appliance" -> Icons.Rounded.HomeRepairService
    "ac" -> Icons.Rounded.AcUnit
    "beauty" -> Icons.Rounded.Spa
    "agriculture" -> Icons.Rounded.Agriculture
    "vehicle" -> Icons.Rounded.CarRepair
    "transport" -> Icons.Rounded.LocalShipping
    "equipment" -> Icons.Rounded.Handyman
    "it" -> Icons.Rounded.Computer
    "education" -> Icons.Rounded.School
    else -> Icons.Rounded.MiscellaneousServices
}
