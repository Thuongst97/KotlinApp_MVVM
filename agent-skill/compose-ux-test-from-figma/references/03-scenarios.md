# 03. Test scenarios for UI, UX and flow

Goal: decide **what to test** before writing any code. Scenarios go into `<spec-dir>/scenarios.json` (start from [`../templates/scenarios.template.json`](../templates/scenarios.template.json)), so that someone who does not read Kotlin can review them.

A scenario is a Given / When / Then with the IDs it covers:

```json
{
  "id": "SC-009",
  "level": "FLOW",
  "title": "Day/night switch mid-use",
  "given": "climate on, 23°C, fan 2",
  "when": "the Activity is recreated",
  "then": "nothing is lost",
  "covers": ["UX-007"]
}
```

## 1. Three levels

| Level | Set up with | Typical scenario |
|---|---|---|
| UI | `XxxContent(preparedState)` | One per variant × theme: texts, sizes, type, colors, layout |
| UX | `XxxContent(preparedState)` with overrides | One per situation: disabled, longest content, smallest display, font scale, TalkBack, rotary |
| FLOW | The real Activity, with a fake data source | One per user journey, plus the unhappy paths |

## 2. Cover the flow graph systematically

Treat the prototype as a graph: screens and states are nodes, connections are edges.

1. **Every edge at least once.** This is the minimum, and what the FLOW percentage measures.
2. **Every screen reachable from the start.** The script lists unreachable screens.
3. **No dead ends.** The script lists screens with no way out. A system back that Figma does not draw is a `derived` edge.
4. **Main journeys end to end**, as chains of edges: that is how people use the car.
5. **Loops**: go in, come back, go in again. Old state left behind shows up here.
6. **Unhappy paths** at each step. Ask for every screen:

| Question | Typical item |
|---|---|
| What if the button is disabled, or tapped twice quickly? | Nothing happens, or it happens once |
| What if the value is at its limit? | It stays, and the user can see why |
| What if data is loading, empty or wrong? | Designed state is shown, with a way out |
| What if the vehicle signal is missing, late or rejects the change? | Shown value matches the vehicle, not the wish |
| What if someone else changes the value (hard key, rear seat, voice)? | The screen updates |
| What if the user leaves midway (back, home, reverse camera, call)? | State is kept or cancelled, as designed |
| What if day/night, language or the driver changes? | State is kept; the right user's data is shown |
| What if the car starts moving? | The system or the app restricts as specified |

If Figma has no answer, add an `unclear` item. Finding undesigned states before coding is one of the most useful results of this phase.

## 3. Choose values

- **Boundaries:** minimum, maximum, one step past each.
- **Longest content:** widest number, longest translation, largest supported font scale on the smallest supported display.
- **Combinations:** do not multiply everything. Test each dimension alone, then add the known risky pairs (longest text + smallest display, off + dark).

## 4. Priorities

| Priority | Meaning |
|---|---|
| P0 | Safety, legal, or the main function fails. Must be verified before release |
| P1 | A designed behavior or accessibility need is broken |
| P2 | Visual detail with little effect on use |

The user or product owner decides the priorities. Propose them, and ask for a check in the review.
