"""
Pydantic Schemas for Authentication Requests and Responses.
Exact wire compatibility with Yakusoku Android AuthClient and AuthModels.
Timestamps are expressed as 64-bit integer epoch milliseconds.
"""

from typing import Optional
from pydantic import BaseModel, ConfigDict, EmailStr, Field


class RegisterRequest(BaseModel):
    username: str = Field(..., min_length=3, max_length=50, description="Unique username")
    email: EmailStr = Field(..., description="Unique user email address")
    password: str = Field(..., min_length=8, max_length=128, description="User password")


class LoginRequest(BaseModel):
    emailOrUsername: str = Field(..., min_length=1, description="Account email or username")
    password: str = Field(..., min_length=1, description="Account password")


class RefreshRequest(BaseModel):
    refreshToken: str = Field(..., min_length=1, description="Cryptographic opaque refresh token")


class LogoutRequest(BaseModel):
    refreshToken: Optional[str] = Field(default=None, description="Optional refresh token to revoke")


class AuthUserResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    username: str
    email: str
    avatarUrl: Optional[str] = None
    createdAt: int = Field(..., description="Epoch milliseconds")


class AuthTokensResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    accessToken: str
    refreshToken: Optional[str] = None
    expiresAt: int = Field(..., description="Epoch milliseconds")


class AuthResponse(BaseModel):
    user: AuthUserResponse
    tokens: AuthTokensResponse


class MessageResponse(BaseModel):
    message: str
