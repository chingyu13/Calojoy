#!/bin/bash

# User Creation
curl -i -X POST http://localhost:8080/users \                             ─╯
-H "Content-Type: application/json" \
-d '{"email":"alice", "password": "hello"}'

# Profile Creation
curl -i -u alice:hello \                                                  ─╯
  -X POST http://localhost:8080/users/profile \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Alice Smith",
    "email": "alice@example.com",
    "mobile": "0412345678",
    "gender": "FEMALE",
    "dateOfBirth": "2004-03-03",
    "height": 165.0,
    "weight": 60.0,
    "location": "Sydney"
  }'


# Profile GET
curl -i -u alice:hello http://localhost:8080/users/profile 

