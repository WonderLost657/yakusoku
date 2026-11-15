import pytest


@pytest.mark.asyncio
async def test_username_conflict_rolls_back_and_preserves_session(client):
    headers=[]
    for name in ('first_user','second_user'):
        response=await client.post('/api/v1/auth/register',json={'username':name,'email':name+'@example.com','password':'ValidTestPassword123!'})
        assert response.status_code == 201, response.text
        headers.append({'Authorization':'Bearer '+response.json()['tokens']['accessToken']})
    conflict=await client.patch('/api/v1/users/me',headers=headers[1],json={'username':'first_user'})
    assert conflict.status_code == 409
    profile=await client.get('/api/v1/users/me',headers=headers[1])
    assert profile.json()['username'] == 'second_user'
    assert (await client.patch('/api/v1/users/me',headers=headers[1],json={'username':'new_unique'})).status_code == 200
