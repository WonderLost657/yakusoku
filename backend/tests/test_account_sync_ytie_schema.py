import pytest
from pydantic import ValidationError
from app.schemas.account_sync_ytie import PlaybackSession, PlaybackTimeline


def session():
    return {'playbackSessionId':'00000000-0000-4000-8000-000000000001', 'appSessionId':'app-session', 'canonicalAnimeKey':'anilist:1', 'anilistId':1, 'episodeKey':'provider:1:' + 'a' * 64, 'sourceId':1, 'editionKey':'edition:' + 'b' * 24, 'startedAtUtcMs':100, 'endedAtUtcMs':200, 'startedMonotonicMs':10, 'endedMonotonicMs':110, 'initialPositionMs':0, 'finalPositionMs':10, 'episodeDurationMs':100, 'activeWatchMs':10, 'mediaConsumedMs':10, 'pausedMs':0, 'bufferingMs':0, 'pipMs':0, 'wallClockMs':10, 'completionState':'PARTIAL', 'errorCategory':'NONE', 'lastSpeed':1.0, 'seekCount':0, 'pauseCount':0, 'bufferCount':0, 'isIncomplete':False, 'activeViewingWindows':[{'startUtcMs':100,'endUtcMs':110}]}


def timeline():
    return {'episodeKey':'provider:1:' + 'a' * 64, 'editionKey':'edition:' + 'b' * 24, 'intervals':[{'startMs':0,'endMs':10,'visitCount':1,'realWorldWatchMs':10,'editionKey':'edition:' + 'b' * 24}], 'pauses':[{'positionMs':10,'durationMs':2,'occurredAtUtcMs':100}], 'seeks':[{'fromMs':10,'toMs':20,'direction':'FORWARD','occurredAtUtcMs':110}]}


def test_session_is_bounded_and_has_no_freeform_fields():
    assert PlaybackSession.model_validate(session()).activeViewingWindows[0].endUtcMs == 110
    with pytest.raises(ValidationError):
        PlaybackSession.model_validate({**session(), 'episodeKey':'local_episode:42'})
    with pytest.raises(ValidationError):
        PlaybackSession.model_validate({**session(), 'selectedQuality':'https://example.test/secret'})
    with pytest.raises(ValidationError):
        PlaybackSession.model_validate({**session(), 'activeViewingWindows':[{'startUtcMs':10,'endUtcMs':1}]})
    with pytest.raises(ValidationError):
        PlaybackSession.model_validate({**session(), 'activeViewingWindows':[{'startUtcMs':1,'endUtcMs':2}]*513})


def test_timeline_requires_matching_editions_and_valid_nested_fields():
    assert PlaybackTimeline.model_validate(timeline()).seeks[0].toMs == 20
    with pytest.raises(ValidationError):
        PlaybackTimeline.model_validate({**timeline(), 'intervals':[{'startMs':0,'endMs':10,'visitCount':1,'realWorldWatchMs':10,'editionKey':'other'}]})
    with pytest.raises(ValidationError):
        PlaybackTimeline.model_validate({**timeline(), 'pauses':[{'positionMs':10,'durationMs':2,'occurredAtUtcMs':100,'reason':'private'}]})
