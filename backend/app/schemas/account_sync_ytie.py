"""Bounded portable playback data; enabled only with a verified client adapter."""
import re
from typing import Literal
from pydantic import BaseModel, ConfigDict, Field, model_validator


class Wire(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)


class Window(Wire):
    startUtcMs: int = Field(ge=0, le=2**63-1)
    endUtcMs: int = Field(ge=0, le=2**63-1)

    @model_validator(mode="after")
    def ordered(self):
        if self.endUtcMs < self.startUtcMs:
            raise ValueError("window ends before it starts")
        return self


class PlaybackSession(Wire):
    playbackSessionId: str = Field(min_length=1, max_length=64)
    appSessionId: str = Field(min_length=1, max_length=64)
    canonicalAnimeKey: str = Field(min_length=1, max_length=512)
    anilistId: int | None = Field(ge=1, le=2**31-1)
    episodeKey: str = Field(min_length=1, max_length=512)
    sourceId: int | None = Field(ge=-(2**63), le=2**63-1)
    editionKey: str = Field(min_length=1, max_length=512)
    startedAtUtcMs: int = Field(ge=0, le=2**63-1)
    endedAtUtcMs: int = Field(ge=0, le=2**63-1)
    startedMonotonicMs: int = Field(ge=0, le=2**63-1)
    endedMonotonicMs: int | None = Field(ge=0, le=2**63-1)
    initialPositionMs: int = Field(ge=0, le=2**63-1)
    finalPositionMs: int = Field(ge=0, le=2**63-1)
    episodeDurationMs: int | None = Field(ge=0, le=2**63-1)
    activeWatchMs: int = Field(ge=0, le=2**63-1)
    mediaConsumedMs: int = Field(ge=0, le=2**63-1)
    pausedMs: int = Field(ge=0, le=2**63-1)
    bufferingMs: int = Field(ge=0, le=2**63-1)
    pipMs: int = Field(ge=0, le=2**63-1)
    wallClockMs: int = Field(ge=0, le=2**63-1)
    completionState: Literal["COMPLETED", "ERROR", "INTERRUPTED", "PARTIAL"]
    errorCategory: Literal["NONE", "EXTENSION_RESOLUTION", "SOURCE_UNAVAILABLE", "NETWORK_TIMEOUT", "NETWORK_HTTP", "UNSUPPORTED_MEDIA", "DECODER_ERROR", "NO_PLAYABLE_STREAMS", "HTTP_SERVER_FAILURE", "PROCESS_INTERRUPTION", "UNKNOWN"]
    lastSpeed: float = Field(ge=0.1, le=16, allow_inf_nan=False)
    seekCount: int = Field(ge=0, le=2**31-1)
    pauseCount: int = Field(ge=0, le=2**31-1)
    bufferCount: int = Field(ge=0, le=2**31-1)
    isIncomplete: bool
    activeViewingWindows: list[Window] = Field(max_length=512)

    @model_validator(mode="after")
    def validate_identity(self):
        from uuid import UUID
        UUID(self.playbackSessionId)
        if not re.fullmatch(r"(?:anilist:[1-9][0-9]*|provider:-?[0-9]+:[0-9a-f]{64})", self.canonicalAnimeKey):
            raise ValueError("anime identity is not portable")
        if not re.fullmatch(r"provider:-?[0-9]+:[0-9a-f]{64}", self.episodeKey):
            raise ValueError("episode identity is not portable")
        if not re.fullmatch(r"edition:(?:[0-9a-f]{24}|legacy_imported)", self.editionKey):
            raise ValueError("edition identity is not portable")
        for value in (self.canonicalAnimeKey, self.episodeKey, self.editionKey, self.appSessionId):
            if '://' in value or '\n' in value or '\r' in value:
                raise ValueError("invalid playback identity")
        if self.endedAtUtcMs is not None and self.endedAtUtcMs < self.startedAtUtcMs:
            raise ValueError("session ends before it starts")
        return self


class Interval(Wire):
    startMs: int = Field(ge=0, le=2**63-1)
    endMs: int = Field(ge=0, le=2**63-1)
    visitCount: int = Field(ge=1, le=2**31-1)
    realWorldWatchMs: int = Field(ge=0, le=2**63-1)
    editionKey: str | None = Field(max_length=512)

    @model_validator(mode="after")
    def ordered(self):
        if self.endMs < self.startMs or (self.editionKey and '://' in self.editionKey):
            raise ValueError("invalid interval")
        return self


class Pause(Wire):
    positionMs: int = Field(ge=0, le=2**63-1)
    durationMs: int = Field(ge=0, le=2**63-1)
    occurredAtUtcMs: int = Field(ge=0, le=2**63-1)


class Seek(Wire):
    fromMs: int = Field(ge=0, le=2**63-1)
    toMs: int = Field(ge=0, le=2**63-1)
    direction: Literal["FORWARD", "BACKWARD", "JUMP"]
    occurredAtUtcMs: int = Field(ge=0, le=2**63-1)


class PlaybackTimeline(Wire):
    episodeKey: str = Field(min_length=1, max_length=512)
    editionKey: str = Field(min_length=1, max_length=512)
    intervals: list[Interval] = Field(max_length=512)
    pauses: list[Pause] = Field(max_length=512)
    seeks: list[Seek] = Field(max_length=512)

    @model_validator(mode="after")
    def validate_identity(self):
        if not re.fullmatch(r"provider:-?[0-9]+:[0-9a-f]{64}", self.episodeKey) or not re.fullmatch(r"edition:(?:[0-9a-f]{24}|legacy_imported)", self.editionKey):
            raise ValueError("invalid playback identity")
        if any(interval.editionKey not in (None, self.editionKey) for interval in self.intervals):
            raise ValueError("interval belongs to another edition")
        return self
