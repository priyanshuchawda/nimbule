# M0 exit checklist

| Exit criterion | Status | Evidence / reason |
|---|---|---|
| Relevant device facts have provenance | Partial | Historical records and live read split by evidence class; not every master-corpus line revalidated |
| Source subsystems mapped | Partial | All 84 Kotlin files enumerated and grouped; lifecycle/scheduling owners reviewed in detail, not every file line-by-line |
| Recurring work and wake alarms identified | Complete at source level | See event matrix; runtime alarm/job snapshot is time-specific |
| Android API contracts referenced | Complete for planning | Official docs listed with limitations |
| Hardware relevance decisions recorded | Complete | CPU/GPU/memory/power policy |
| Functional requirements frozen | Partial | Baseline behaviors written; freshness tolerances still need user decision |
| Reproducible M1 plan drafted | Complete | Planned only; no M1 experiments run |
| Installed build matches source | Not met | API/build/backup values differ; identity unresolved |
| Widget dimensions/placement verified | Not met | Not exposed in reviewed dump |
| M0 documentation in repository | Complete | This directory |
| Independent review | Pending | Report awaits user review |

**Disposition:** M0 evidence pack is ready for review but is not fully exit-qualified. Do not treat device runtime measurements as validation of current source until the installed build identity discrepancy is resolved safely. M1 has not begun.
