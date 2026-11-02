from abc import ABC, abstractmethod
import logging
from typing import Any, Dict, List, Optional
from dataclasses import dataclass

logger = logging.getLogger(__name__)


@dataclass
class PushMessage:
    token: str
    title: str
    body: str
    data: Dict[str, str]
    notification_id: Optional[str] = None


@dataclass
class PushResult:
    token: str
    success: bool
    error: Optional[str] = None
    is_invalid_token: bool = False


class PushDeliveryProvider(ABC):
    @abstractmethod
    async def send_batch(self, messages: List[PushMessage]) -> List[PushResult]:
        """Deliver a batch of push notifications to devices."""
        pass


class NoOpPushDeliveryProvider(PushDeliveryProvider):
    """
    Default provider when Firebase credentials or external push providers are not configured.
    Enables full in-app notifications and WorkManager background polling without failing or crashing.
    """
    async def send_batch(self, messages: List[PushMessage]) -> List[PushResult]:
        logger.debug(f"NoOpPushDeliveryProvider: {len(messages)} messages queued for in-app / WorkManager polling.")
        return [
            PushResult(
                token=m.token,
                success=True,
                error=None,
                is_invalid_token=False,
            )
            for m in messages
        ]


class FCMPushDeliveryProvider(PushDeliveryProvider):
    """
    Firebase Cloud Messaging provider.
    Initializes lazily if firebase_admin is installed and credentials exist.
    Never crashes backend jobs if unconfigured.
    """
    def __init__(self, service_account_path: Optional[str] = None):
        self.service_account_path = service_account_path
        self._initialized = False

    def _ensure_initialized(self) -> bool:
        if self._initialized:
            return True
        try:
            import firebase_admin
            from firebase_admin import credentials

            if not firebase_admin._apps:
                if self.service_account_path:
                    cred = credentials.Certificate(self.service_account_path)
                    firebase_admin.initialize_app(cred)
                else:
                    firebase_admin.initialize_app()
            self._initialized = True
            return True
        except Exception as e:
            logger.warning(f"FCM initialization skipped or failed: {e}")
            return False

    async def send_batch(self, messages: List[PushMessage]) -> List[PushResult]:
        if not self._ensure_initialized():
            return [
                PushResult(
                    token=m.token,
                    success=False,
                    error="FCM not configured",
                    is_invalid_token=False,
                )
                for m in messages
            ]

        try:
            from firebase_admin import messaging

            fcm_messages = [
                messaging.Message(
                    notification=messaging.Notification(
                        title=m.title,
                        body=m.body,
                    ),
                    data=m.data,
                    token=m.token,
                )
                for m in messages
            ]

            response = messaging.send_each(fcm_messages)
            results = []
            for i, resp in enumerate(response.responses):
                token = messages[i].token
                if resp.success:
                    results.append(PushResult(token=token, success=True))
                else:
                    err = str(resp.exception)
                    is_invalid = "UNREGISTERED" in err or "INVALID_ARGUMENT" in err
                    results.append(PushResult(token=token, success=False, error=err, is_invalid_token=is_invalid))
            return results
        except Exception as e:
            logger.error(f"FCM send error: {e}")
            return [
                PushResult(token=m.token, success=False, error=str(e), is_invalid_token=False)
                for m in messages
            ]
