package com.example.domain

import java.util.Locale

data class CityOption(
    val name: String,
    val region: String,
    val lat: Double,
    val lng: Double
)

object CityCatalog {
    val cities: List<CityOption> = listOf(
        CityOption("Bengaluru", "Karnataka, India", 12.9716, 77.5946),
        CityOption("Tumakuru", "Karnataka, India", 13.3379, 77.1173),
        CityOption("Sira", "Karnataka, India", 13.7410, 76.9042),
        CityOption("Madhugiri", "Karnataka, India", 13.6610, 77.2125),
        CityOption("Mysuru", "Karnataka, India", 12.2958, 76.6394),
        CityOption("Mangaluru", "Karnataka, India", 12.9141, 74.8560),
        CityOption("Chennai", "Tamil Nadu, India", 13.0827, 80.2707),
        CityOption("Hyderabad", "Telangana, India", 17.3850, 78.4867),
        CityOption("Mumbai", "Maharashtra, India", 19.0760, 72.8777),
        CityOption("Pune", "Maharashtra, India", 18.5204, 73.8567),
        CityOption("New Delhi", "Delhi, India", 28.6139, 77.2090),
        CityOption("Kolkata", "West Bengal, India", 22.5726, 88.3639),
        CityOption("Kochi", "Kerala, India", 9.9312, 76.2673),
        CityOption("Jaipur", "Rajasthan, India", 26.9124, 75.7873),
        CityOption("Ahmedabad", "Gujarat, India", 23.0225, 72.5714),
        CityOption("San Francisco", "California, USA", 37.7749, -122.4194),
        CityOption("New York", "New York, USA", 40.7128, -74.0060),
        CityOption("Seattle", "Washington, USA", 47.6062, -122.3321),
        CityOption("London", "United Kingdom", 51.5072, -0.1276),
        CityOption("Toronto", "Canada", 43.6532, -79.3832),
        CityOption("Singapore", "Singapore", 1.3521, 103.8198),
        CityOption("Dubai", "UAE", 25.2048, 55.2708),
        CityOption("Sydney", "Australia", -33.8688, 151.2093)
    )

    fun resolveCoordinates(cityName: String): Pair<Double, Double> {
        val clean = cityName.trim().lowercase(Locale.US)
        if (clean.isBlank()) return 0.0 to 0.0
        val matched = cities.firstOrNull {
            it.name.lowercase(Locale.US) == clean || clean.contains(it.name.lowercase(Locale.US))
        }
        return if (matched != null) {
            matched.lat to matched.lng
        } else {
            // Deterministic fallback inside central map bounds if user enters a custom hometown
            val hash = clean.hashCode()
            val lat = 15.0 + ((hash and 0xFF) / 255.0) * 14.0
            val lng = 74.0 + (((hash shr 8) and 0xFF) / 255.0) * 12.0
            lat to lng
        }
    }

    fun clusterByCity(persons: List<PersonNode>): List<CityCluster> {
        return persons
            .filter { it.city.isNotBlank() }
            .groupBy { it.city.trim() }
            .map { (city, list) ->
                val sample = list.first()
                val (lat, lng) = if (sample.cityLat != 0.0 || sample.cityLng != 0.0) {
                    sample.cityLat to sample.cityLng
                } else {
                    resolveCoordinates(city)
                }
                CityCluster(
                    cityName = city,
                    lat = lat,
                    lng = lng,
                    persons = list.sortedBy { it.fullName }
                )
            }
            .sortedByDescending { it.persons.size }
    }
}
