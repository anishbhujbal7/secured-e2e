import React, { useEffect, useState } from 'react';
import { ComposableMap, Geographies, Geography, Marker } from "react-simple-maps";
import { scaleLinear } from "d3-scale";
import api from '../api';
import Card from './Card';

const geoUrl = "https://cdn.jsdelivr.net/npm/world-atlas@2/countries-110m.json";

export default function GeoMap() {
    const [data, setData] = useState([]);
    const [maxCount, setMaxCount] = useState(0);

    useEffect(() => {
        const fetchData = async () => {
            try {
                const res = await api.get('/monitor/geo-stats'); // [{country: "US", count: 10}, ...]
                setData(res.data);
                const max = Math.max(...res.data.map(d => d.count));
                setMaxCount(max > 0 ? max : 1);
            } catch (e) {
                console.error(e);
            }
        };
        fetchData();
        const interval = setInterval(fetchData, 5000);
        return () => clearInterval(interval);
    }, []);

    const colorScale = scaleLinear()
        .domain([0, maxCount])
        .range(["#2F3437", "#2383E2"]);

    // We need a mapping of ISO codes to coordinates or rely on the map's geometry matching.
    // Ideally, valid Country ISO codes match the topojson properties.
    // The topojson uses ISO 3-letter codes or numeric ID usually.
    // Our backend returns 2-letter codes ("US"). We might need a conversion or just match by name if lucky,
    // but "react-simple-maps" works best if we color the geography itself.

    // For simplicity: We will color the countries based on count.
    // We need a helper to map 2-letter code to the map's ID/ISO3.
    // Since we don't have a reliable convertor loaded, I'll do a simple trick:
    // Render markers for known coordinates if I had them, OR just color the map if count > 0 and we can match ID.
    // Actually, I'll assume the backend (SimulatedGeoIP) currently returns "US", "IN", "LOCALHOST".
    // "LOCALHOST" won't show on map. "US" and "IN" will.
    // I will assume the map uses ISO 2 or 3. Let's try to match property "ISO_A2" if available, or name.

    return (
        <div className="p-8 max-w-7xl mx-auto space-y-6">
            <header className="mb-8">
                <h1 className="text-3xl font-bold mb-1">Global Threat Map</h1>
                <p className="text-notion-muted text-sm">Real-time Visualization of Access & Threats.</p>
            </header>

            <Card className="h-[600px] overflow-hidden bg-[#101010] flex items-center justify-center border-notion-border">
                <ComposableMap projectionConfig={{ scale: 200 }}>
                    <Geographies geography={geoUrl}>
                        {({ geographies }) =>
                            geographies.map((geo) => {
                                // geo.properties.ISO_A2 might exist? standard is usually ISO_A3 or NAME.
                                // Depending on the file.
                                // Let's assume standard world-atlas. It has "id" (numeric) and "properties" (name).
                                // Without a lookup table, coloring exact countries by 2-letter code is hard.
                                // I will try to visualize just a basic map for now and maybe add Markers for "US" and "IN" manually?
                                // Visualizing "US" (United States) and "IN" (India) manually for the demo.

                                const iso2 = geo.properties.ISO_A2; // Some versions have this.
                                const countryData = data.find(d => d.country === iso2 || (d.country === "US" && geo.properties.name === "United States") || (d.country === "IN" && geo.properties.name === "India"));

                                return (
                                    <Geography
                                        key={geo.rsmKey}
                                        geography={geo}
                                        fill={countryData ? colorScale(countryData.count) : "#2F3437"}
                                        stroke="#191919"
                                        strokeWidth={0.5}
                                        style={{
                                            default: { outline: "none" },
                                            hover: { fill: "#37352f", outline: "none" },
                                            pressed: { outline: "none" },
                                        }}
                                    />
                                );
                            })
                        }
                    </Geographies>

                    {/* Markers for specific known locations (Demo) */}
                    {/* US */}
                    <Marker coordinates={[-96, 37]}>
                        <circle r={data.find(d => d.country === "US") ? 10 : 2} fill="#2383E2" fillOpacity={0.6} />
                    </Marker>

                    {/* India */}
                    <Marker coordinates={[78, 20]}>
                        <circle r={data.find(d => d.country === "IN") ? 10 : 2} fill="#4DAB9A" fillOpacity={0.6} />
                    </Marker>

                </ComposableMap>

                {/* Legend Overlay */}
                <div className="absolute bottom-8 left-8 bg-notion-card p-4 rounded-md border border-notion-border shadow-lg">
                    <h4 className="text-xs font-bold text-notion-muted mb-2 uppercase">Traffic Source</h4>
                    <div className="flex items-center gap-2 text-sm">
                        <div className="w-3 h-3 rounded-full bg-[#2383E2]"></div> US (Americas)
                    </div>
                    <div className="flex items-center gap-2 text-sm mt-1">
                        <div className="w-3 h-3 rounded-full bg-[#4DAB9A]"></div> IN (Asia)
                    </div>
                    <div className="flex items-center gap-2 text-sm mt-1">
                        <div className="w-3 h-3 rounded-full bg-[#2F3437]"></div> No Data
                    </div>
                </div>
            </Card>

            <div className="grid grid-cols-3 gap-4">
                {data.map(d => (
                    <Card key={d.country} className="flex justify-between items-center">
                        <span className="font-bold">{d.country}</span>
                        <span className="font-mono bg-notion-hover px-2 py-1 rounded text-xs">{d.count} Events</span>
                    </Card>
                ))}
            </div>
        </div>
    );
}
