"""
Pydantic Schemas for User Profiles and Management.
"""

from typing import Optional
from pydantic import BaseModel, ConfigDict, EmailStr, Field


class UserProfileResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    username: str
    email: EmailStr
    avatarUrl: Optional[str] = None
    createdAt: int = Field(..., description="Epoch milliseconds")
    isActive: bool = True


class UserUpdateRequest(BaseModel):
    username: Optional[str] = Field(default=None, min_length=3, max_length=50)
    avatarUrl: Optional[str] = Field(default=None, max_length=1024)
