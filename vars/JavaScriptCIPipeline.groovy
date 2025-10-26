def call(Map configMap){
    pipeline {
        agent any
        tools {
            nodejs "nodejs-22-6-0" // The name you set in Global Tool Config
        }
        options{
            disableConcurrentBuilds()
            disableResume()
            timeout(time: 1, unit: "HOURS")
        }
        parameters {
            booleanParam(name: 'CodeAnalysisDependencyCheck', defaultValue: true, description: 'is not it required Code Analysis and Dependency Check?')
            booleanParam(name: 'DeployToStage', defaultValue: false, description: 'is it required Deploy to stage,Toggle this value')
        }
        environment {
            APP_VERSION = ''
            COMPONENT = configMap.get('component')
            REGION = 'ap-south-1'
            PROJECT = configMap.get('project')
            REPO = configMap.get('repo')
            ACCOUNT_ID = '361769585646'
            
        }
        stages {
            stage('Read JSON') {
                steps {
                    script {
                        def packageJson = readJSON file: 'package.json'
                        APP_VERSION = packageJson.version
                        echo "${APP_VERSION}"
                    }
                }
            }
            stage('Build'){
                steps{
                    sh '''
                        npm install --no-audit
                        npm run build --configuration=production
                    '''
                }
            }   
            stage('Code Analysis and Testing'){
                when {
                    expression{
                        params.CodeAnalysisDependencyCheck == true
                    }
                }
                parallel{ 
                    stage('Check Dependabot Alerts') {
                        environment { 
                            GITHUB_TOKEN = credentials('dependabot-token')
                        }
                        steps {
                            script {
                                // Fetch alerts from GitHub
                                def response = sh(
                                    script: """
                                        curl -s -H "Accept: application/vnd.github+json" \
                                            -H "Authorization: token ${GITHUB_TOKEN}" \
                                            https://api.github.com/repos/${REPO}/dependabot/alerts
                                    """,
                                    returnStdout: true
                                ).trim()
            
                                // Parse JSON
                                def json = readJSON text: response
            
                                // Filter alerts by severity
                                def criticalOrHigh = json.findAll { alert ->
                                    def severity = alert?.security_advisory?.severity?.toLowerCase()
                                    def state = alert?.state?.toLowerCase()
                                    return (state == "open" && (severity == "critical" || severity == "high"))
                                }
            
                                if (criticalOrHigh.size() > 0) {
                                    error "❌ Found ${criticalOrHigh.size()} HIGH/CRITICAL Dependabot alerts. Failing pipeline!"
                                } else {
                                    echo "✅ No HIGH/CRITICAL Dependabot alerts found."
                                }
                            }
                        }
                    }
                    stage('Unit Testing') {
                        steps {
                            script {
                                // Run tests in CI mode (headless browser, single run)
                                sh 'npm run test -- --watch=false --browsers=ChromeHeadless --code-coverage'

                                // Publish JUnit test results (if reporter configured in karma.conf.js)
                                junit '**/test-results/**/*.xml'

                                // Optionally, archive coverage reports
                                publishHTML([
                                    allowMissing: true,
                                    alwaysLinkToLastBuild: true,
                                    keepAll: true,
                                    reportDir: 'coverage',
                                    reportFiles: 'index.html',
                                    reportName: 'Code Coverage Report'
                                ])
                            }
                        }
                    }
                    stage('Sonar Scan') {
                        environment {
                            scannerHome = tool 'sonar-7.2'
                        }
                        steps {
                            script {
                                withSonarQubeEnv('sonar-7.2') {
                                    sh """
                                        cd ${env.WORKSPACE}
                                        echo ${env.WORKSPACE}
                                        ${env.scannerHome}/bin/sonar-scanner
                                    """
                                }
                            }
                        }
                    }
                    
                }
            } 
            stage("Quality Gate") {
                steps {
                        timeout(time: 1, unit: 'HOURS') {
                        waitForQualityGate abortPipeline: true 
                    }
                }
            }
            // stage('containerization') {
            //     steps {
            //         script {
            //             withAWS(credentials: 'aws-authentication', region: 'ap-south-1') {
            //                 sh """
            //                     aws ecr get-login-password --region ${REGION} | docker login --username AWS --password-stdin ${ACCOUNT_ID}.dkr.ecr.ap-south-1.amazonaws.com
            //                     docker build -t ${ACCOUNT_ID}.dkr.ecr.ap-south-1.amazonaws.com/${PROJECT}/${COMPONENT}:${APP_VERSION} .
            //                     docker push ${ACCOUNT_ID}.dkr.ecr.ap-south-1.amazonaws.com/${PROJECT}/${COMPONENT}:${APP_VERSION}
            //                     aws ecr start-image-scan --repository-name ${PROJECT}/${COMPONENT} --image-id imageTag=${APP_VERSION} --region ${REGION}
            //                     aws ecr wait image-scan-complete --repository-name ${PROJECT}/${COMPONENT} --image-id imageTag=${APP_VERSION} --region ${REGION}
            //                 """
            //             }
            //         }
            //     }
            // }
            // stage('Check Scan Results') {
            //         steps {
            //             script {
            //                 withAWS(credentials: 'aws-authentication', region: 'ap-south-1') {
            //                 // Fetch scan findings
            //                     def findings = sh(
            //                         script: """
            //                             aws ecr describe-image-scan-findings \
            //                             --repository-name ${PROJECT}/${COMPONENT} \
            //                             --image-id imageTag=${APP_VERSION} \
            //                             --region ${REGION} \
            //                             --output json
            //                         """,
            //                         returnStdout: true
            //                     ).trim()

            //                     // Parse JSON
            //                     def json = readJSON text: findings

            //                     def highCritical = json.imageScanFindings.findings.findAll {
            //                         it.severity == "HIGH" || it.severity == "CRITICAL"
            //                     }

            //                     if (highCritical.size() > 0) {
            //                         echo "❌ Found ${highCritical.size()} HIGH/CRITICAL vulnerabilities!"
            //                         currentBuild.result = 'FAILURE'
            //                         error("Build failed due to vulnerabilities")
            //                     } else {
            //                         echo "✅ No HIGH/CRITICAL vulnerabilities found."
            //                 }
            //             }
            //         }
            //     }
            // }
            // stage('Trigger Deploy') {
            //     when{
            //         expression { params.DeployToStage }
            //     }
            //     steps {
            //         steps{
            //             sh 'sleep 5s'
            //         }
            //     }
            // }
        }
        post { 
            always { 
                deleteDir()
            }
            success {
                echo "\033[33m Pipeline completed successfully. Performing success actions... \033[0m"
                // Add additional actions here if needed, like sending success notifications
            }
            failure { 
                echo "\033[35m Pipeline failed. Triggering failure response... \033[0m"
                // send notification
            }
            unstable {
                echo "\033[34m Pipeline marked as unstable. Reviewing issues...\033[0m"
                // Send notification or take action for unstable builds, if needed
            }
            aborted {
                echo "\033[33m Pipeline was aborted. Clearing any partial artifacts...\033[0m"
                // Any specific actions for aborted jobs
            }
        }
    }
}