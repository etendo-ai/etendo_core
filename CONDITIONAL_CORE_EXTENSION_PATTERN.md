# Pattern: conditionally adapting Core behaviour from a module

Goal: let a module (Etendo Go or any other) relax or change a Core mechanism
without patching Core unconditionally. Without the module, Core behaves exactly as before.

## Pattern: preference-based flag (default = original behaviour)

1. Core reads a documented preference (`AD_Preference.property`) at the
   point where it enforces the rule. If the preference is absent, the original
   behaviour applies.
2. The module ships the preference as module data (`AD_PREFERENCE`, property = the flag,
   value `Y`). Installing the module enables the adaptation; uninstalling it removes it.
3. Core never references the module by name, so any module can use the same flag.

- Database triggers/functions: `AD_GET_PREFERENCE_VALUE(property, 'Y', client, org, NULL, NULL, NULL)`
  (precedent: `M_RESERVATION_TRG`). Always default to the restrictive value.
- Java (callouts, hooks, event observers, processes): `Preferences.getPreferenceValue(...)`
  with the same property name; for richer cases expose a CDI `@Qualifier`/`Instance<>`
  extension point and let the module register an implementation.

## Mechanisms and recommended option

| Core mechanism | Recommended option |
|---|---|
| DB trigger / validation | Preference flag read in the trigger |
| Callout, event handler, hook | Preference flag, or CDI extension point (`Instance<T>`) |
| Process definition | Module-owned process/parameters; Core flag only if the check is in Core |
| Window/field behaviour | Module AD data (display logic, preference) |

## How a module ships the flag

Core declares the property (`AD_REF_LIST` entry of the preference property reference,
value `AllowPriceListChangeWithLines`), so it is selectable in the Preference window.
The module ships only the `AD_PREFERENCE` record as module data:

- `PROPERTY` = `AllowPriceListChangeWithLines`, `ISPROPERTYLIST` = `Y`, `VALUE` = `Y`.
- Visible at client `0` / organization `0`, with no role, user or window, so
  `AD_GET_PREFERENCE_VALUE` resolves it for every client without conflicts.
- A second preference with the same visibility and a different value is a conflict:
  Core then treats the flag as `N` and keeps the restriction.

## Applied case: price list / currency change on documents with lines

Both triggers raised `@20502@` when the price list (and currency, on orders) changed on a
document that already has lines:

- Invoices: `C_INVOICE_TRG` (price list).
- Orders and quotations: `C_ORDER_CHK_RESTRINCTIONS_TRG` (price list and currency).
- Shipments (`M_INOUT_*`) have no such check, so nothing is gated there.

Each trigger reads the preference in its own exception block; not found, conflict or any
error means `N`. Only the price list / currency part of the condition is gated:
`C_BPartner_ID` changes still raise `@20502@`, and processed documents are still protected by `@20501@`.

## Impact on other flows

Core does not recalculate anything when the gate is open. Line prices, taxes, totals and the
payment schedule stay expressed in the old price list and currency. The module that enables
the flag must leave the document consistent (reprice lines, recompute taxes and totals)
before it is completed; `C_INVOICE_POST` and `C_ORDER_POST1` run only at completion.
Without the preference nothing changes for any installation.

## Java-side options

For callouts, event handlers, hooks and processes written in Java, use the same preference
(`Preferences.getPreferenceValue(property, true, client, org, user, role, window)`, treating
`PropertyException` as the restrictive default), or expose a CDI extension point
(`Instance<T>` of an interface) that the module implements. These are described patterns;
no Java extension point is added by this change.

## Checklist for a new use of the pattern

- Name the property `Allow<Rule>`, declare it in Core as a preference property and document it here.
- Default (no preference) must equal today's behaviour; keep error codes unchanged.
- Gate only the part of the condition the module needs.
- The module ships the preference as data; add a test with and without it
  (see `org.openbravo.test.preference.PriceListChangeWithLinesPreferenceTest`).

## Publication

This file is the source text. The final publication place is the Etendo documentation site.
