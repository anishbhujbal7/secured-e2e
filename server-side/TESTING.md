# Zero-Trust Communication Server - Testing Guide

## 📋 Testing Overview

This project includes comprehensive testing at multiple levels:
- **Unit Tests**: Test individual components in isolation
- **Integration Tests**: Test component interactions and system integration
- **WebSocket Tests**: Test real-time messaging functionality

## 🧪 Test Structure

### Unit Tests (Per Phase)

#### Phase 4: Repository Tests
- `ClientRepositoryTest` - Client CRUD operations
- `MessageRepositoryTest` - Message storage and retrieval
- `VaultComplaintRepositoryTest` - Complaint logging

#### Phase 5: Security Tests
- `SecurityUtilsTest` - SPKI pin calculation and keystore validation

#### Phase 12: Session Management Tests
- `SessionRegistryTest` - Session registration and online status

#### Phase 14: Message Routing Tests
- `MessageRoutingServiceTest` - Online/offline routing logic

#### Phase 21: Audit Logging Tests
- `AuditServiceTest` - Verification of audit marker and structured output
- `SignalingHandlerTest` - Integration with audit service for connection events

### Integration Tests (After Every 5 Phases)

#### Phases 1-5: Foundation Integration
**File**: `FoundationIntegrationTest.java`
- Database connectivity
- Entity persistence
- Transaction management
- Repository operations

#### Phases 6-10: Vault Integration
**File**: `VaultIntegrationTest.java`
- MockVault endpoints
- Vault registration flow
- Complaint handling
- End-to-end Vault communication

#### Phases 11-15: WebSocket Integration
**File**: `WebSocketIntegrationTest.java`
- WebSocket connection establishment
- Authentication flow
- Message routing (online clients)
- Offline message storage
- End-to-end messaging

#### Phases 16-20: System Integration
**File**: `SystemIntegrationTest.java`
- Application startup
- Health endpoints
- Monitoring endpoints
- Exception handling
- Complete system integration

## 🚀 Running Tests

### Run All Tests
```bash
mvn test
```

### Run Specific Test Class
```bash
mvn test -Dtest=ClientRepositoryTest
```

### Run Integration Tests Only
```bash
mvn test -Dtest=*IntegrationTest
```

### Run Unit Tests Only
```bash
mvn test -Dtest=*Test -Dtest=!*IntegrationTest
```

### Run with Coverage
```bash
mvn test jacoco:report
```

## 📊 Test Coverage Goals

- **Unit Test Coverage**: 80%+ for services and utilities
- **Integration Test Coverage**: All major workflows
- **WebSocket Test Coverage**: All message types and flows

## 🔍 Test Categories

### 1. Repository Tests
Test database operations:
- ✅ CRUD operations
- ✅ Custom queries
- ✅ Transaction behavior
- ✅ Index usage

### 2. Service Tests
Test business logic:
- ✅ Message routing decisions
- ✅ Session management
- ✅ Vault communication
- ✅ Error handling

### 3. Integration Tests
Test component interactions:
- ✅ Database + Repository
- ✅ Service + Repository
- ✅ Controller + Service
- ✅ WebSocket + Service

### 4. WebSocket Tests
Test real-time messaging:
- ✅ Connection lifecycle
- ✅ Authentication flow
- ✅ Message routing
- ✅ Offline delivery

## 🎯 Test Scenarios

### Authentication Tests
1. Valid AUTH message → Success
2. Missing AUTH → Connection closed
3. AUTH timeout → Connection closed
4. Duplicate AUTH → Handled gracefully

### Message Routing Tests
1. Online recipient → Immediate delivery
2. Offline recipient → Store in database
3. Reconnection → Deliver offline messages
4. Multiple offline messages → Batch delivery

### Vault Tests
1. Registration on startup → Success
2. SPKI pin calculation → Correct format
3. Complaint reception → Logged to database
4. MockVault endpoints → Proper responses

### Health Monitoring Tests
1. `/api/health` → Returns UP status
2. `/api/health/tls` → Returns endpoint count
3. `/api/health/sessions` → Returns active count
4. `/api/health/vault` → Returns registration status

### Audit Trail Tests
1. **Connection Event** → Logged with `[AUDIT] CONNECTION` in `audit.log`
2. **Auth Success** → Logged with `[AUDIT] AUTH_SUCCESS` in `audit.log`
3. **Message Routed** → Logged with `[AUDIT] MESSAGE_ROUTED` in `audit.log`
4. **Registration** → Logged with `[AUDIT] VAULT_REG_SUCCESS` in `audit.log`

## 🛠️ Test Configuration

### Test Profile
Tests use `application-test.yml` with:
- In-memory H2 database
- Reduced logging
- MockVault enabled
- Fast timeouts for testing

### Test Dependencies
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-test</artifactId>
    <scope>test</scope>
</dependency>
```

## 📝 Writing New Tests

### Unit Test Template
```java
@ExtendWith(MockitoExtension.class)
class MyServiceTest {
    @Mock
    private MyRepository repository;
    
    @InjectMocks
    private MyService service;
    
    @Test
    void testMyMethod() {
        // Arrange
        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        
        // Act
        Result result = service.myMethod(1L);
        
        // Assert
        assertNotNull(result);
        verify(repository).findById(1L);
    }
}
```

### Integration Test Template
```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class MyIntegrationTest {
    @Autowired
    private TestRestTemplate restTemplate;
    
    @Test
    void testEndpoint() {
        ResponseEntity<String> response = restTemplate.getForEntity(
            "/api/endpoint", 
            String.class
        );
        
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }
}
```

## 🐛 Debugging Tests

### Enable Debug Logging
```yaml
logging:
  level:
    com.zerotrust.server: DEBUG
```

### Run Single Test with Debug
```bash
mvn test -Dtest=MyTest#testMethod -X
```

### View Test Reports
```bash
# HTML report
open target/surefire-reports/index.html

# Coverage report (after jacoco:report)
open target/site/jacoco/index.html
```

## ✅ Continuous Integration

### Pre-commit Checks
```bash
# Run all tests
mvn clean test

# Check code coverage
mvn test jacoco:report
mvn jacoco:check
```

### CI Pipeline
1. Compile code
2. Run unit tests
3. Run integration tests
4. Generate coverage report
5. Fail if coverage < 80%

## 🎓 Best Practices

1. **Arrange-Act-Assert**: Structure all tests clearly
2. **One Assertion Per Test**: Keep tests focused
3. **Descriptive Names**: Use `testMethodName_Scenario_ExpectedResult`
4. **Clean Up**: Always clean up test data in `@AfterEach`
5. **Mock External Dependencies**: Don't call real Vault in tests
6. **Fast Tests**: Keep unit tests under 100ms
7. **Isolated Tests**: Tests should not depend on each other

## 📚 Additional Resources

- [JUnit 5 Documentation](https://junit.org/junit5/docs/current/user-guide/)
- [Mockito Documentation](https://javadoc.io/doc/org.mockito/mockito-core/latest/org/mockito/Mockito.html)
- [Spring Boot Testing](https://docs.spring.io/spring-boot/docs/current/reference/html/features.html#features.testing)
- [WebSocket Testing](https://docs.spring.io/spring-framework/docs/current/reference/html/web.html#websocket-testing)
