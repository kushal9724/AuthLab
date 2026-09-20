# Authentication, SSO & OAuth Learning Journey

**Date:** August 9, 2026

## Goal

Learn authentication, SSO, OAuth 2.0, OpenID Connect, and related
alternatives by understanding the problems that led to each technology
and implementing a local microservice application from first principles.

The learning philosophy:

> Never introduce a technology until we have experienced the problem it
> solves.

The goal is to understand **why** each protocol, token, cookie,
redirect, signature, and component exists---not merely how to integrate
it.

------------------------------------------------------------------------

# 1. Initial Goal

The user wants to learn:

-   SSO
-   OAuth
-   Other authentication alternatives
-   How they differ
-   How to implement them in a local microservice application
-   The conceptual foundations before implementation

The proposed learning path is to build the system incrementally rather
than starting with a framework such as Keycloak or Spring Security.

------------------------------------------------------------------------

# 2. Authentication Concepts

## Authentication vs Authorization

### Authentication

Answers:

> Who are you?

Example:

``` text
User ID = 12345
Authenticated = Yes
```

### Authorization

Answers:

> What are you allowed to do?

Example:

``` text
User 12345

Can create posts
Can delete own posts
Cannot delete database
```

Authentication establishes identity. Authorization determines
permissions.

------------------------------------------------------------------------

# 3. Why Authentication Exists

Initially imagine a simple website with a login form:

``` text
Username: alice
Password: ********
```

The browser sends:

``` http
POST /login

username=alice
password=secret123
```

The server needs a database containing user information.

A naive design would be:

``` text
Users

ID | Username | Password
-------------------------
1  | alice    | secret123
2  | bob      | qwerty
```

But passwords must never be stored in plaintext. They should be stored
as strong password hashes.

------------------------------------------------------------------------

# 4. HTTP Is Stateless

After Alice logs in, suppose the server returns:

``` http
200 OK

Welcome Alice!
```

Alice then requests:

``` http
GET /profile
```

The server does not automatically know that this request belongs to
Alice.

HTTP requests are independent:

``` text
Request 1
   ↓
Response
   ↓
Request 2
```

The server needs a mechanism to associate later requests with the
authenticated user.

------------------------------------------------------------------------

# 5. First Solution: Sessions

The user independently proposed a session-based design.

Create a sessions table:

``` text
Sessions

session_key
user_id
created_at
expires_at
```

Login flow:

``` text
Alice
  ↓
POST /login
  ↓
Check password
  ↓
Generate unique random session key
  ↓
Store session in database
  ↓
Send session key to client
```

Subsequent requests:

``` text
Request
  ↓
Session key
  ↓
Find session in database
  ↓
Check expiration
  ↓
Find user
  ↓
Allow / reject request
```

Important distinction:

> A session represents a logged-in user, not a network connection.

HTTP connections are short-lived. A session can survive across many
requests.

------------------------------------------------------------------------

# 6. The Browser Needs to Remember the Session

The next problem is:

> Where should the browser store the session identifier, and how should
> it automatically send it back to the server?

The user proposed storing the token persistently in the browser and
associating it with the server.

A refinement was identified:

> The token should be associated with the website/domain rather than an
> IP address.

Reasons:

-   Domains are stable.
-   Servers can move to different IP addresses.
-   Load balancers and multiple servers can exist.
-   IP addresses should not define user identity.

This reasoning leads naturally to **HTTP cookies**.

A cookie lets the server tell the browser:

``` text
Remember:

SessionID = A92KS81XX

for this website.
```

The browser can then automatically send the cookie with later requests.

------------------------------------------------------------------------

# 7. Never Trust the Client

The user initially proposed making tokens non-editable.

The key security principle discovered:

> You cannot prevent a user from modifying data on their own machine.

A user controls:

-   Browser storage
-   Developer tools
-   Browser extensions
-   Custom HTTP clients
-   curl
-   Python scripts
-   Network requests

Therefore:

> **Never trust the client. Validate everything on the server.**

If a user changes:

``` text
SessionID = A92KS81XX
```

to:

``` text
SessionID = ADMIN123
```

the server should simply reject it if that session does not exist.

The real security mechanism is not preventing modification. It is making
modification useless.

------------------------------------------------------------------------

# 8. Random Session IDs

A session ID should be:

-   Random
-   Cryptographically secure
-   Long enough to make guessing infeasible
-   Unrelated to the user's identity
-   Expirable
-   Revocable

For example:

``` text
c4f0d6b9bdb74b0d94ef4f8c2c6c3f12
```

The session ID itself does not need to contain Alice's information.

The server maps:

``` text
Session ID
    ↓
Database
    ↓
Alice
```

This is one major difference between traditional stateful sessions and
self-contained tokens.

------------------------------------------------------------------------

# 9. Tamper Detection

The user then proposed:

> Add a checksum so the token cannot be tampered with.

A normal checksum is insufficient for malicious tampering because the
attacker could modify the data and recompute the checksum.

For example:

``` text
Data
+
CRC
```

An attacker can change both.

Instead, the server can use a cryptographic mechanism involving a secret
known only to the server, such as an HMAC:

``` text
Signature = HMAC(data, server_secret)
```

The client may modify the data, but cannot generate a valid signature
without the server's secret.

This leads naturally toward signed tokens.

------------------------------------------------------------------------

# 10. Scaling Problem

A traditional session requires a database lookup:

``` text
Request
  ↓
Session ID
  ↓
Database lookup
  ↓
User
  ↓
Authorization
```

At very large scale, every request performing a database lookup can
become expensive.

The user proposed a solution:

> Instead of generating only a random token, encode the user
> information, issue time, and expiry time into the token.

Conceptually:

``` json
{
  "userId": 123,
  "issuedAt": "...",
  "expiresAt": "..."
}
```

Then sign it.

The server can:

1.  Verify the signature.
2.  Read the user identity.
3.  Check expiry.
4.  Avoid a session database lookup for every request.

This independently arrived at the core idea behind **JWT-like
self-contained tokens**.

------------------------------------------------------------------------

# 11. Authentication vs Authorization in Tokens

The user correctly challenged whether roles should be placed inside an
authentication token.

Their position:

> The authentication token is meant for authentication, not
> authorization.

The distinction:

``` text
Authentication
    ↓
Who is this user?

Authorization
    ↓
What may this user do?
```

A token could contain only identity information:

``` json
{
  "userId": 123,
  "issuedAt": "...",
  "expiresAt": "..."
}
```

Authorization can then be handled separately.

Advantages:

-   Permissions remain current.
-   User changes can take effect immediately.
-   Cleaner separation of concerns.

Disadvantages:

-   Authorization may require an additional database or service call.
-   That can increase latency and create a dependency on the
    authorization service.

Some real systems include authorization claims in tokens for
performance, while others keep authorization decisions separate. It is
an architectural trade-off rather than an absolute rule.

A useful principle:

> The authentication token's primary purpose is establishing identity.
> Authorization claims may be included when the performance/freshness
> trade-off makes that appropriate.

------------------------------------------------------------------------

# 12. Stateless Logout

The user proposed:

> Just delete the token on the client side because the server is
> stateless.

For the current browser, this works:

``` text
Browser
  ↓
Delete token
  ↓
Future request has no token
  ↓
401 Unauthorized
```

However, a problem appears if an attacker has already copied the token.

Example:

``` text
9:00 AM
Alice logs in
Token valid until 9:00 PM

10:00 AM
Attacker obtains a copy

11:00 AM
Alice logs out and deletes her local token
```

The attacker still possesses:

``` text
JWT
```

and can continue using it until expiry if the server has no revocation
state.

This reveals an important trade-off:

### Stateful session

Logout:

``` text
Delete server-side session
```

All copies become invalid.

### Stateless token

Logout:

``` text
Delete local token
```

Other copies may remain valid until expiration.

------------------------------------------------------------------------

# 13. Common Solutions to Stateless Revocation

Several approaches exist.

## Short-lived access tokens

``` text
Access Token
5–15 minutes

Refresh Token
Days/weeks
```

A stolen access token has a limited lifetime.

## Revocation list

Keep a server-side list of revoked tokens.

This reintroduces server state.

## Token versioning

Store a version per user:

``` text
Alice
TokenVersion = 7
```

Token:

``` json
{
  "userId": 123,
  "tokenVersion": 7
}
```

Increment the server-side version:

``` text
TokenVersion = 8
```

Old tokens become invalid.

Again, server-side state is introduced.

------------------------------------------------------------------------

# 14. Important Architectural Lesson

Modern authentication is rarely purely stateless.

A common hybrid design is:

``` text
High-frequency API requests
        ↓
Short-lived access token
        ↓
Mostly stateless validation

Authentication/session management
        ↓
Some server-side state
        ↓
Refresh tokens
Revocation
Logout
Password changes
Session management
```

This balances performance with security and control.

------------------------------------------------------------------------

# 15. SSO

Single Sign-On means a user can authenticate once and access multiple
applications.

Conceptually:

``` text
             Identity Provider
                    |
          +---------+---------+
          |         |         |
        Forum      Shop      Blog
```

The applications trust a central Identity Provider (IdP).

The user does not need separate credentials for each application.

SSO can be implemented using different protocols, including:

-   OpenID Connect
-   SAML
-   Other identity federation mechanisms

------------------------------------------------------------------------

# 16. OAuth 2.0

OAuth is primarily about **delegated authorization**.

Example:

``` text
User
  ↓
Google
  ↓
Authorization
  ↓
Application
```

The application can obtain permission to access resources without
receiving the user's Google password.

A useful analogy:

> OAuth is like giving a valet a limited valet ticket instead of giving
> them your house keys.

OAuth itself does not define user authentication in the way OIDC does.

------------------------------------------------------------------------

# 17. OpenID Connect

OpenID Connect (OIDC) is an identity layer built on top of OAuth 2.0.

OAuth can provide:

> Permission to access a resource.

OIDC additionally provides:

> Information about the authenticated user.

For example, an ID Token may contain claims such as:

``` json
{
  "sub": "12345",
  "name": "Alice",
  "email": "alice@example.com"
}
```

When using "Sign in with Google", OIDC is generally involved.

------------------------------------------------------------------------

# 18. SAML

SAML is an older but still widely used enterprise federation protocol.

Characteristics:

-   XML-based
-   Signed assertions
-   Browser-based authentication flows
-   Very common in enterprise environments

Typical pattern:

``` text
Employee
   ↓
Company Identity Provider
   ↓
Salesforce / Workday / Jira / etc.
```

SAML and OIDC can both be used to implement enterprise SSO.

------------------------------------------------------------------------

# 19. Overall Conceptual Evolution

The journey so far:

``` text
Passwords
    ↓
Sessions
    ↓
Cookies
    ↓
Scaling problem
    ↓
Self-contained tokens
    ↓
Tampering problem
    ↓
Cryptographic signatures
    ↓
JWT-like tokens
    ↓
Revocation / logout problem
    ↓
Short-lived access tokens
    ↓
Refresh tokens
    ↓
OAuth 2.0
    ↓
OpenID Connect
    ↓
SSO
```

The important learning principle is:

> Every technology should be understood as a response to a problem or
> trade-off in the previous design.

------------------------------------------------------------------------

# 20. Practical Project: AuthLab

The practical project will be called:

``` text
AuthLab
```

The long-term architecture will evolve toward:

``` text
                     Internet
                         |
                     NGINX
                         |
                   API Gateway
                         |
          +--------------+--------------+
          |              |              |
      Frontend       Mobile App       Admin
          |              |              |
          +--------------+--------------+
                         |
                   Auth Service
                         |
                    PostgreSQL
                         |
          +--------------+--------------+
          |              |              |
        Users         Products        Orders
```

Later the project can include:

-   Redis
-   OAuth providers
-   Keycloak
-   Google login
-   GitHub login
-   Refresh tokens
-   RBAC
-   Multi-tenancy
-   MFA
-   Passkeys/WebAuthn

------------------------------------------------------------------------

# 21. Learning Approach

The user will act as the engineer.

The assistant acts as the principal architect/reviewer.

The assistant will:

-   Define requirements.
-   Give the next problem to solve.
-   Explain concepts when needed.
-   Challenge assumptions.
-   Review architecture.
-   Perform security reviews.
-   Ask "what if?" questions.
-   Avoid immediately giving solutions when the user can reason them
    out.

The user should propose designs before being shown the industry-standard
solution.

------------------------------------------------------------------------

# 22. Sprint 1 Assignment

## Objective

Build the simplest possible authentication server.

Do **not** implement sessions, cookies, JWT, OAuth, or SSO yet.

We deliberately want to experience the problems first.

## Technology

Use:

-   Java
-   Spring Boot
-   Spring Web
-   Spring Data JPA
-   H2 initially
-   BCrypt for password hashing
-   IntelliJ IDEA
-   Git

Do **not** use Spring Security yet.

Do not use:

-   Sessions
-   Cookies
-   JWT
-   OAuth
-   Security filters
-   Keycloak

------------------------------------------------------------------------

# 23. Project Structure

Recommended:

``` text
auth-lab/

    auth-service/

        controller/
        service/
        repository/
        entity/
        dto/
        config/
```

------------------------------------------------------------------------

# 24. Sprint 1 Requirements

## User registration

Endpoint:

``` http
POST /register
```

Request:

``` json
{
  "username": "alice",
  "password": "secret"
}
```

Store:

``` text
id
username
password_hash
```

Never store plaintext passwords.

------------------------------------------------------------------------

## Login

Endpoint:

``` http
POST /login
```

Request:

``` json
{
  "username": "alice",
  "password": "secret"
}
```

For correct credentials:

``` text
200 OK
```

For wrong credentials:

``` text
401 Unauthorized
```

For an unknown user:

``` text
401 Unauthorized
```

------------------------------------------------------------------------

# 25. Database

Initially use H2.

One table:

``` text
users

id
username
password_hash
```

Username should be unique.

Passwords must be stored only as secure password hashes.

------------------------------------------------------------------------

# 26. Sprint 1 Constraints

Do not implement:

``` text
❌ Sessions
❌ Cookies
❌ JWT
❌ OAuth
❌ OpenID Connect
❌ Spring Security
❌ Authorization
```

We intentionally stop after basic registration and login.

------------------------------------------------------------------------

# 27. Definition of Done

The implementation should demonstrate:

1.  Spring Boot application starts successfully.
2.  User registration works.
3.  Passwords are hashed.
4.  Plaintext passwords are never persisted.
5.  Duplicate usernames are handled.
6.  Login works with correct credentials.
7.  Incorrect credentials return 401.
8.  Unknown users return 401.
9.  Code is organized into layers.
10. The database contains the expected user records.

------------------------------------------------------------------------

# 28. How the Implementation Will Be Verified

The implementation will be reviewed like a real software engineering
code review.

The user can provide:

-   Project structure
-   Entity
-   Controller
-   Service
-   Repository
-   DTOs
-   Password hashing implementation
-   API responses
-   Database output/screenshot
-   Git diff or commit
-   Postman/Bruno collection if useful

The review will examine:

### Architecture

-   Layer separation
-   Responsibilities
-   Dependency direction
-   DTO usage

### Security

-   Password storage
-   Password comparison
-   Error responses
-   Information leakage
-   Input validation
-   Credential handling

### Data integrity

-   Unique username
-   Constraints
-   Race conditions
-   Transaction behavior

### API behavior

-   HTTP status codes
-   Validation
-   Error handling
-   Consistent response structure

### Edge cases

Examples:

``` text
What happens if username is missing?

What happens if password is empty?

What happens if two users register the same username simultaneously?

What happens if the database fails?

What happens if an unknown username is submitted?

Is the response leaking whether an account exists?
```

The implementation is considered done only after it survives this
review.

------------------------------------------------------------------------

# 29. Tools and Workflow

The user installed Codex in the project folder.

The intended workflow is:

``` text
Assistant
  ↓
Architecture / requirements / review

Codex
  ↓
Implementation assistance

User
  ↓
Tests / decisions / code ownership

Assistant
  ↓
Code review / security review / next design challenge
```

The assistant cannot automatically see the user's local project,
terminal, or Codex session unless the relevant code/output is shared or
otherwise made available through an accessible integration.

------------------------------------------------------------------------

# 30. Long-Term Roadmap

### Phase 1 --- Authentication Fundamentals

Build:

``` text
Password hashing
Sessions
Cookies
CSRF
JWT
Refresh tokens
Revocation
Logout
```

### Phase 2 --- Identity Provider

Build:

``` text
auth-service

/register
/login
/logout
/refresh
/userinfo
/.well-known/...
```

### Phase 3 --- Microservices

Add:

``` text
API Gateway
User Service
Product Service
Order Service
Notification Service
```

### Phase 4 --- OAuth 2.0

Understand and implement:

-   Authorization Code flow
-   Client credentials
-   Scopes
-   Redirect URIs
-   Authorization server
-   Resource server
-   Access tokens
-   Refresh tokens

### Phase 5 --- OpenID Connect

Learn:

-   ID Tokens
-   UserInfo
-   Discovery
-   JWKS
-   Claims
-   Relying Parties

### Phase 6 --- Enterprise Authentication

Compare the custom implementation with:

-   Keycloak
-   Auth0
-   Azure AD / Microsoft Entra
-   Okta
-   Google Identity

The goal is to recognize these systems as implementations of concepts
already understood from first principles.

------------------------------------------------------------------------

# 31. Core Principles

The following principles emerged repeatedly during the discussion.

### Never trust the client

Anything the client sends can be modified.

``` text
Cookies
JWTs
Headers
Forms
Hidden fields
Query parameters
JSON
```

All must be validated server-side.

### Authentication and authorization are separate concerns

Authentication establishes identity.

Authorization determines permissions.

### Statelessness is a trade-off

Stateless tokens improve scalability but make immediate revocation
harder.

### Stateful systems provide control

Sessions allow immediate server-side invalidation.

### Modern systems often use a hybrid

Short-lived access tokens provide efficient request processing while
refresh-token/session infrastructure provides control over longer-lived
authentication state.

### Understand the problem before the technology

The core learning method is:

``` text
Build
  ↓
Find problem
  ↓
Reason about solution
  ↓
Build improved version
  ↓
Discover new trade-off
  ↓
Repeat
```

This is the central philosophy of the AuthLab journey.
