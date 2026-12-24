package com.frostcoregames.shiftpay.trucker

/**
 * Applies the truck type chosen during setup. If the driver already has vehicles (setup re-run),
 * only the active vehicle's type changes; otherwise one vehicle is created and made active.
 */
fun TruckerSettings.withSetupTruckType(type: TruckType): TruckerSettings {
    val active = activeVehicle()
    return if (active == null) {
        val v = TruckVehicle(type = type)
        copy(vehicles = listOf(v), activeVehicleId = v.id)
    } else {
        copy(vehicles = vehicles.map { if (it.id == active.id) it.copy(type = type) else it }, activeVehicleId = active.id)
    }
}
