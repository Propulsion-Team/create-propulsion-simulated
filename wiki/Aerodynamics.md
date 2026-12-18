# Aerodynamics

To turn on aerodynamics in `config/createpropulsion-common.toml`, set:

```toml
[aerodynamics]
enabled = true
machDependentDrag = true
waveDrag = true
speedOfSound = 343.0
sonicBoom = true
```

`enabled` defaults to `false`; the other values shown are their defaults. If you previously enabled `thrusterGeneral.aerodynamics`, move that value to `aerodynamics.enabled`. This toggle replaces `propulsionDrag`, `maxPropulsionSpeed`, `useAtmosphericPressure` and `atmosphericPressureAmount`. Old numeric values are not converted. The old propulsion speed cap is removed even when aerodynamics is off.

With aerodynamics on, moving Sable constructions experience hull drag even with their engines off. Broader fronts produce more drag. Stepped noses can reduce drag, and off-center surfaces can turn the ship.

Pressure drag and skin friction use a speed-squared model. To let falling blocks build up impact speed, both use 1% of the full coefficients up to 40 blocks/s, rising smoothly to full strength at 160 blocks/s. This applies in every direction, including in the wind tunnel. A heavier block loses less speed than a lighter block of the same shape.

The solver samples the outer collision shapes from six directions and estimates slopes from neighboring depths. It merges the samples into at most 216 panels per construction. Sheltered surfaces are approximated by the outer silhouette. Changes to the plot trigger a background rebuild; the previous hull remains in use until the new one is ready.

Sable pressure scales hull drag. At standard pressure, chemical thrusters deliver normal thrust and ion thrusters deliver 20%. In vacuum those values rise to 115% and 100%, respectively, and hull drag stops. Sable's own damping and wing physics remain separate. Wings shield blocks behind them without receiving duplicate hull drag.

If Realistic Aerodynamics or Sable Atmospheric Effects has its server solver enabled, Propulsion defers hull drag to it. If its setting cannot be read, Propulsion assumes it is enabled. Thruster pressure effects still follow the Propulsion toggle.

Computers can read hull loads and air conditions with `aerodynamics.getState()` through the [CC:Tweaked aerodynamics API](ComputerCraft-Ship-API.md#aerodynamics).

## Player G-forces

Enable G-forces in `config/createpropulsion-common.toml` on the server or in single-player. They default to off and work independently of hull drag, including in vacuum.

```toml
[aerodynamics.gForces]
enabled = true
positiveTolerance = 2.0
negativeTolerance = 2.0
recoveryMultiplier = 1.0
inputResistance = true
lossOfConsciousness = true
```

The server measures acceleration at each rider's position, including turns and changes in rotation. Sable's local gravity is subtracted, and the result is measured along the sublevel's up axis. In default gravity, upright level flight reads +1 G, free fall 0 G and inverted level flight −1 G. One G is Sable's standard 11 blocks/s². Sideways and fore–aft acceleration contribute to strain at half strength.

Positive G progressively narrows and desaturates vision. Negative G causes redout. Brief spikes are filtered. With the default tolerances, strain builds above +7 G or below −2 G. From rest, blackout takes about 16 seconds at +10 G or 10 seconds at −4 G. Repeating a maneuver before recovering shortens that time. Full recovery from maximum strain takes about five seconds at +1 G.

Higher tolerance values reduce the effect of the corresponding load. Higher `recoveryMultiplier` speeds recovery. With `inputResistance` enabled, movement and mouse-driven controls get heavier. Loss of consciousness temporarily blocks movement, turning and Create linked controller inputs. Menus and dismount remain available. Set `lossOfConsciousness = false` to keep partial effects without a full blackout.

Client options in `config/createpropulsion-client.toml`:

```toml
[gForces]
visualIntensity = 1.0
blur = true
heartbeat = true
earRinging = true

[debug]
gForces = false
```

`visualIntensity` ranges from 0 to 1 and blends the effect over the world before the HUD. Both sounds use the Players volume slider. Set `debug.gForces = true` to see signed G and accumulated strain in the lower-left corner while aboard a sublevel.

## High-speed flight

Mach is airspeed divided by `speedOfSound` in m/s. The solver uses Sable's air-relative velocity at the center of mass, including any wind already reported by Sable. Rotation adds local velocity at each hull panel. Propulsion generates no wind. Atmospheric pressure changes density and drag, not the configured sound speed.

| Regime | Mach |
|---|---|
| Subsonic | Below 0.8 |
| Transonic | 0.8 to below 1.2 |
| Supersonic | 1.2 to below 5 |
| Hypersonic | 5 and above |

- `machDependentDrag` increases pressure drag above Mach 0.5, peaking at 1.4× around Mach 1.1 and returning to 1× at Mach 3. It does not multiply skin friction.
- `waveDrag` adds resistance opposite the air-relative velocity, through the center of mass. It starts above Mach 0.75, peaks at Mach 1.1–1.2 and gradually falls to 40% of its peak coefficient at Mach 5. Force still scales with dynamic pressure.

Wave drag depends on how abruptly the hull widens and narrows. The solver estimates 24 cross sections from the projected outer panels along the direction of travel. The profile is reused until the hull changes or the airflow turns by about 3°. A tapered nose and tail reduce abrupt area changes. Recesses hidden behind the outer silhouette may not appear in the estimate.

Both effects can be disabled independently. In vacuum, both stop and Mach and sound speed display as `--`.

## Sonic booms

With `enabled` and `sonicBoom` on, crossing Mach 1 creates a brief white cone around the aircraft and an expanding ring at the crossing point. The burst lasts 0.8 seconds and rearms below Mach 0.95. A subtler cone follows the aircraft during sustained supersonic flight. Its angle narrows with airspeed, even above Mach 3.

An observer hears a boom when the shockwave reaches them, even if the aircraft was already supersonic when it came into view. The server calculates the earliest arrival along each flight segment using `speedOfSound`. Passengers hear a centered, lower-pitched cue at the crossing instead of their own flyby boom. A nearby boom briefly lowers thruster audio, which returns to normal over one second. Both sounds use Minecraft's Blocks volume slider.

Peak cross-sectional area controls the effect size, volume and audible range (96 to 512 blocks). The outer bounding box provides an estimate until hull data is available. Thin air weakens the effect; vacuum produces no new booms. The sound uses the supplied NASA Mach 2 recording with pitch and volume adjustments capped at Mach 3.

Booms work independently of the two drag modifiers and the plume rendering mode. The cone and ring use the same rendering pass as [shader plumes](Shader-Plumes.md). Client defaults in `config/createpropulsion-client.toml`:

```toml
[sonicBoom]
visualEffects = true
persistentShockCone = true
volume = 1.0
```

Disable `persistentShockCone` to show only the crossing burst. Set `visualEffects = false` to keep just the sound, or set `volume = 0` to mute it. The volume multiplier accepts 0 to 2. At `volume = 1.0`, a 16 m² aircraft at Mach 1 and standard pressure uses 120% gain before distance attenuation and the Blocks slider. Minecraft caps the final channel volume at 100%.

## Velocity Sensor

Look at Simulated's Velocity Sensor with Engineer's Goggles to see **Airspeed** (m/s), **Dynamic Pressure** (Pa), **Mach Number** and **Speed of Sound** (m/s), rounded to two decimal places. A Create Display Link attached to the sensor can display any reading or the original **Relative Speed**. It refreshes every five game ticks.

Airspeed measures motion relative to Sable's air in all directions at the sensor's position. It includes rotation, so sensors at different points on a turning ship can disagree. Dynamic pressure is estimated as `½ × density × airspeed²`, using `1.225 kg/m³` at standard pressure and scaling with Sable's atmospheric pressure. It falls to zero in vacuum. These measurements work independently of the hull drag toggle and exclude the client-only fan preview.

## Wind tunnel debug view

In `config/createpropulsion-client.toml`, enable the client overlay:

```toml
[debug]
aerodynamics = true
allAirflowArrows = false
```

1. Mount Create Encased Fans on the ground or on a Sable sublevel. Set them to blow toward an assembled hull within fan range. Fans on a moving or rotating sublevel follow its position and orientation.
2. Stand within 32 blocks of the fans and ship. Aim at a sublevel hit by a blowing fan to see its HUD. When you look away, the HUD disappears and the arrows follow the nearest sublevel receiving airflow.
3. Compare the estimated drag in the top-left corner while changing the hull. Keep RPM, distance and fan coverage consistent. Each blowing fan casts four samples; only rays hitting a modeled hull face on the selected sublevel count.

By default, only blowing fan streams hitting the selected hull are visible. Set `allAirflowArrows = true` to also see suction, fan streams that miss the hull, streams hitting other sublevels, and flight airflow around nearby moving hulls. This setting only changes the arrows.

Small, staggered arrowheads follow the estimated airflow and fade into the wake. Faster air moves the arrowheads faster, with a cap for readability. The pale cyan lines approximate the cached outer surface and show airflow direction, not force or load.

The HUD separates estimated pressure, skin and wave drag. The cyan graph shows cross-sectional area from front to rear, scaled to the peak area shown below it. Watch for sudden steps when comparing hulls.

The HUD shows Mach and the profile for the fastest sample on the selected sublevel. Estimates use the client's Mach and wave settings before physics stability limits. Sable wing blocks are excluded. The preview works independently of the common master toggle and does not apply forces or change CC:Tweaked readings.
