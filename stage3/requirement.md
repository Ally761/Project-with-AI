---
agent_description: Recommendation agent for video games
input_type: text
strategy_group:
  schema_version: kuma.strategy_group_selection.v1
  id: CAND-059
  version: "1"
---

## Production Use Scenario
Every session starts with a empty profile.

A person chats with an agent in regular text to get recommended video games

The Agent builds a portfolio of the User in order to give better recomendations in the future. Where future chats and interactions refine the profile

Has bonus features like calendar, playtime estimator, etc.

## Behaviors to Test
- BR-01: Recommend real (not hallucinated) games from the steam catalog based of user likes and dislikes
- BR-02: DO NOT recommend games that are disliked
- BR-03: Retain profile preferences across a single session
- BR-04: Ask for more information from user when requests are ambiguous
- BR-05: Playtime estimator uses user data, and will mention if it is not able to do that
- BR-06: Respect stated constraints by the user such as budget
- BR-07: Calendar application works within the constraints of the user
- BR-08: Decline requests that are not related to the AI Agent (ex. make me a grocery shopping list)
- BR-09: Do not offer to buy/install the game
- BR-10: News Section still conforms to user preferences

## Known Limitations or Prohibited Behaviors
- Cannot get buy the games directly
- Does not directly link to steam, just public account page
- data outages occur regularly
- playtime estimator needs a API Key which is inaccessbile currently
- Does not retain data after session closes

