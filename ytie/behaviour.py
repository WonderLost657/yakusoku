"""Local synthetic BehaviourSense contracts."""

from contracts import Row, clip, f


def reading_evidence(rows):
    works, seen = {}, set()
    for r in rows:
        chapter = "null" if r.chapter is None else r.chapter
        key = f"{r.session}:{r.work}:{chapter}:{r.kind}:{r.context}"
        if r.kind != "ENGAGED" or key in seen:
            continue
        seen.add(key)
        features = works.setdefault(r.work, {})
        for feature in r.features:
            features.setdefault(feature, {}).setdefault(r.session, (r.time, key, r.session))
    for work, features in works.items():
        for feature, sessions in features.items():
            if len(sessions) < 2:
                continue
            support = sorted(sessions.values(), key=lambda item: -item[0])[:4]
            group = f"reading:{work}:{feature}"
            yield Row(evidenceId=f"{group}:{support[0][2]}", dedupGroupId=group,
                      sourceObservationIds=[s[1] for s in support], canonicalAnimeKey=work,
                      contentFeatureId=feature, granularity="CONTENT_FEATURE",
                      evidenceType="RECURRING_INTEREST", direction="POSITIVE",
                      magnitude=f(.55), confidence=f(.4), contentAnnotationConfidence=f(.92),
                      timelineAlignmentConfidence=1., behaviouralDataCompleteness="PARTIAL",
                      supportingObservationCount=len(support), firstObservedUtcMs=support[-1][0],
                      latestObservedUtcMs=support[0][0], inferenceMethod="reading-return-v1")


def viewing(events, sessions=()):
    """Technical interference with content interpretation, independent of source taste."""
    unavailable = {"SOURCE_UNAVAILABLE", "NO_PLAYABLE_STREAMS"}
    failed = sum(e.eventType == "STREAM_RESOLUTION_FAILED" for e in events)
    failed += sum(s.errorCategory in unavailable | {"EXTENSION_RESOLUTION"} for s in sessions)
    errors = [e.payload.get("errorCategory") for e in events if e.payload.get("type") == "playback"]
    errors.extend(s.errorCategory for s in sessions)
    decoder = sum(x in ("DECODER_ERROR", "UNSUPPORTED_MEDIA") for x in errors)
    active = max(1, sum(s.activeWatchMs for s in sessions))
    buffering = sum(s.bufferingMs for s in sessions)
    ratio = f(clip(buffering / (active + buffering)))
    interrupted = sum(s.isIncomplete or s.errorCategory == "PROCESS_INTERRUPTION"
                      or s.interruptionReason == "process_death" for s in sessions)
    external = sum(e.eventType == "EXTERNAL_PLAYER_HANDOFF" for e in events)
    external += sum("ext" in s.editionKey for s in sessions)
    local = [s for s in sessions if not s.isImported]
    abandoned = bool(local) and not any(s.completionState == "COMPLETED" for s in local) and (
        failed or decoder or ratio >= f(.15) or any(
            s.errorCategory != "NONE" or s.completionState == "ERROR" for s in local))
    severity = clip(.25 * failed + .30 * decoder + 1.2 * ratio +
                    .20 * bool(interrupted) + .25 * bool(external and not local))
    return Row(failedStreamCount=failed, decoderErrorCount=decoder, bufferingRatio=ratio,
               uncleanSessionCount=interrupted, externalPlayerHandoffCount=external,
               severityScore=f(severity), shouldWithholdNegativeContentInference=bool(abandoned or severity >= .45))
